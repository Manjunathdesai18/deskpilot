package dev.deskpilot.ai;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.deskpilot.ai.TriageService.TriageOutcome;
import dev.deskpilot.knowledge.KnowledgeService;
import dev.deskpilot.knowledge.KnowledgeService.KnowledgeMatch;
import dev.deskpilot.sla.SlaService;
import dev.deskpilot.shared.error.ApiException;
import dev.deskpilot.tickets.CitationRef;
import dev.deskpilot.tickets.SystemTicket;
import dev.deskpilot.tickets.TicketDtos.TicketDetail;
import dev.deskpilot.tickets.TicketPriority;
import dev.deskpilot.tickets.TicketService;
import dev.deskpilot.tickets.TriageStatus;
import dev.deskpilot.tickets.TriageUpdate;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

/**
 * AI triage pipeline: retrieve knowledge, ask the configured provider for structured output,
 * validate it, and only then mutate the ticket. Low-confidence results are routed to a human.
 */
@Service
public class TriageService {

    private static final Logger log = LoggerFactory.getLogger(TriageService.class);

    private static final Set<String> URGENT_WORDS = Set.of(
            "urgent", "asap", "outage", "down", "production", "critical", "breach", "locked",
            "cannot access", "can't access", "charged twice", "security");
    private static final Set<String> HIGH_WORDS = Set.of(
            "error", "failed", "failure", "broken", "not working", "blocked", "refund", "cancel",
            "immediately", "504", "500", "timeout", "bug");
    private static final Set<String> LOW_WORDS = Set.of(
            "question", "how do i", "feature request", "suggestion", "when you have time", "curious");
    private static final Set<String> NEGATIVE_WORDS = Set.of(
            "angry", "frustrated", "unacceptable", "terrible", "worst", "upset", "disappointed",
            "urgent", "charged twice", "lost", "broken", "failed", "error");
    private static final Set<String> POSITIVE_WORDS = Set.of(
            "thanks", "thank you", "love", "great", "appreciate", "excellent", "awesome");

    private static final Map<String, Set<String>> CATEGORY_WORDS = Map.of(
            "billing", Set.of("bill", "billing", "invoice", "charge", "charged", "refund", "payment",
                    "subscription", "price", "receipt", "plan", "card", "credit"),
            "technical", Set.of("api", "error", "bug", "crash", "timeout", "webhook", "integration",
                    "sso", "token", "500", "504", "login", "server", "database", "latency"),
            "account", Set.of("password", "reset", "locked", "access", "account", "profile", "email",
                    "2fa", "totp", "verification", "signin", "log in"),
            "shipping", Set.of("order", "delivery", "tracking", "shipped", "address", "package",
                    "courier", "arrive", "dispatch"),
            "data", Set.of("export", "delete", "gdpr", "privacy", "data", "download", "retention"),
            "feature_request", Set.of("feature", "request", "roadmap", "suggestion", "would like",
                    "support for", "addition"));

    private static final int MAX_RESPONSE_TOKENS = 800;

    private final TicketService ticketService;
    private final KnowledgeService knowledgeService;
    private final SlaService slaService;
    private final AiProperties properties;
    private final ObjectMapper objectMapper;
    private final MeterRegistry meterRegistry;
    private final RestClient restClient;

    public TriageService(TicketService ticketService, KnowledgeService knowledgeService, SlaService slaService,
                         AiProperties properties, ObjectMapper objectMapper, MeterRegistry meterRegistry) {
        this.ticketService = ticketService;
        this.knowledgeService = knowledgeService;
        this.slaService = slaService;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.meterRegistry = meterRegistry;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) Duration.ofSeconds(Math.max(2, properties.timeoutSeconds())).toMillis());
        factory.setReadTimeout((int) Duration.ofSeconds(Math.max(2, properties.timeoutSeconds())).toMillis());
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public TicketDetail triage(UUID tenantId, UUID ticketId, boolean force) {
        SystemTicket ticket = ticketService.findSystemTicket(tenantId, ticketId)
                .orElseThrow(() -> ApiException.notFound("Ticket not found"));
        if (!force && (ticket.triageStatus() == TriageStatus.TRIAGED
                || ticket.triageStatus() == TriageStatus.NEEDS_REVIEW)) {
            return ticketService.get(tenantId, ticketId);
        }
        long started = System.nanoTime();
        try {
            List<KnowledgeMatch> matches = knowledgeService.retrieve(tenantId,
                    ticket.subject() + "\n" + ticket.description(), 3);
            TriageOutcome heuristic = heuristic(ticket, matches);
            TriageOutcome outcome = heuristic;
            if (remoteEnabled()) {
                try {
                    outcome = remote(ticket, matches).orElse(heuristic);
                } catch (Exception ex) {
                    log.warn("AI provider failed for ticket {}; using local triage: {}", ticketId, ex.getMessage());
                }
            }
            boolean needsReview = outcome.needsHuman()
                    || outcome.confidence() < properties.confidenceThreshold()
                    || outcome.citations().isEmpty();
            TriageStatus status = needsReview ? TriageStatus.NEEDS_REVIEW : TriageStatus.TRIAGED;
            ticketService.applyTriage(tenantId, ticketId, new TriageUpdate(
                    outcome.category(), outcome.priority(), outcome.sentiment(), outcome.confidence(),
                    outcome.summary(), outcome.suggestedReply(), outcome.citations(), status));
            slaService.recalculate(tenantId, ticketId);
            return ticketService.get(tenantId, ticketId);
        } catch (RuntimeException ex) {
            ticketService.markTriageFailed(tenantId, ticketId, ex.getMessage());
            throw ex;
        } finally {
            meterRegistry.timer("deskpilot.ai.triage.duration").record(Duration.ofNanos(System.nanoTime() - started));
        }
    }

    private boolean remoteEnabled() {
        String provider = properties.provider() == null ? "heuristic" : properties.provider().toLowerCase(Locale.ROOT);
        if ("heuristic".equals(provider)) {
            return false;
        }
        if ("openai".equals(provider) && (properties.apiKey() == null || properties.apiKey().isBlank())) {
            log.warn("AI_PROVIDER=openai but OPENAI_API_KEY is empty; using local triage");
            return false;
        }
        return "openai".equals(provider) || "ollama".equals(provider);
    }

    private java.util.Optional<TriageOutcome> remote(SystemTicket ticket, List<KnowledgeMatch> matches) throws Exception {
        List<String> articleIds = matches.stream().map(match -> match.articleId().toString()).toList();
        String systemPrompt = """
                You are DeskPilot's support triage worker. Return a single JSON object only, no markdown.
                Schema: {"category": string, "priority": "LOW|NORMAL|HIGH|URGENT", "sentiment": "positive|neutral|negative",
                "confidence": number 0..1, "summary": string, "suggestedReply": string,
                "citationIds": [string], "needsHuman": boolean}.
                Categories: billing, technical, account, shipping, data, feature_request, general.
                Only cite these knowledge-base article IDs: %s.
                If evidence is weak, set needsHuman=true and confidence below 0.75.
                """.formatted(articleIds);
        String userPrompt = "Subject: " + ticket.subject() + "\nFrom: " + ticket.requesterName()
                + " <" + ticket.requesterEmail() + ">\n\n" + ticket.description();
        Map<String, Object> body = Map.of(
                "model", properties.model(),
                "temperature", 0.2,
                "max_tokens", MAX_RESPONSE_TOKENS,
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userPrompt)));
        String base = properties.baseUrl().endsWith("/")
                ? properties.baseUrl().substring(0, properties.baseUrl().length() - 1) : properties.baseUrl();
        RestClient.RequestBodySpec request = restClient.post().uri(base + "/chat/completions")
                .contentType(MediaType.APPLICATION_JSON);
        if (properties.apiKey() != null && !properties.apiKey().isBlank()) {
            request.header("Authorization", "Bearer " + properties.apiKey());
        }
        String response = request.body(objectMapper.writeValueAsString(body)).retrieve().body(String.class);
        if (response == null) {
            return java.util.Optional.empty();
        }
        JsonNode root = objectMapper.readTree(response);
        String content = root.path("choices").path(0).path("message").path("content").asText("");
        int start = content.indexOf('{');
        int end = content.lastIndexOf('}');
        if (start < 0 || end <= start) {
            return java.util.Optional.empty();
        }
        JsonNode json = objectMapper.readTree(content.substring(start, end + 1));
        String category = json.path("category").asText("general").toLowerCase(Locale.ROOT).trim();
        if (!CATEGORY_WORDS.containsKey(category) && !"general".equals(category)) {
            category = "general";
        }
        TicketPriority priority;
        try {
            priority = TicketPriority.valueOf(json.path("priority").asText("NORMAL").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            priority = TicketPriority.NORMAL;
        }
        double confidence = Math.max(0, Math.min(1, json.path("confidence").asDouble(0.5)));
        String summary = json.path("summary").asText("").trim();
        String reply = json.path("suggestedReply").asText("").trim();
        boolean needsHuman = json.path("needsHuman").asBoolean(false);
        List<CitationRef> citations = new ArrayList<>();
        for (JsonNode idNode : json.path("citationIds")) {
            try {
                UUID id = UUID.fromString(idNode.asText());
                for (KnowledgeMatch match : matches) {
                    if (match.articleId().equals(id)) {
                        citations.add(new CitationRef(match.articleId(), match.title()));
                        break;
                    }
                }
            } catch (IllegalArgumentException ignored) {
                // Providers occasionally invent IDs; drop them rather than cite nothing real.
            }
        }
        if (citations.isEmpty()) {
            citations = matches.stream().map(match -> new CitationRef(match.articleId(), match.title())).toList();
        }
        if (summary.isBlank()) {
            summary = "The model did not return a summary.";
        }
        if (reply.isBlank()) {
            reply = "Thanks for reaching out. A teammate will follow up shortly.";
        }
        return java.util.Optional.of(new TriageOutcome(category, priority,
                json.path("sentiment").asText("neutral"), confidence, summary, reply,
                citations, needsHuman, properties.provider()));
    }

    private TriageOutcome heuristic(SystemTicket ticket, List<KnowledgeMatch> matches) {
        String text = (ticket.subject() + " " + ticket.description()).toLowerCase(Locale.ROOT);
        String category = "general";
        int bestHits = 0;
        for (Map.Entry<String, Set<String>> entry : CATEGORY_WORDS.entrySet()) {
            int hits = 0;
            for (String word : entry.getValue()) {
                if (text.contains(word)) {
                    hits++;
                }
            }
            if (hits > bestHits) {
                bestHits = hits;
                category = entry.getKey();
            }
        }
        TicketPriority priority = TicketPriority.NORMAL;
        if (containsAny(text, URGENT_WORDS)) {
            priority = TicketPriority.URGENT;
        } else if (containsAny(text, HIGH_WORDS)) {
            priority = TicketPriority.HIGH;
        } else if (containsAny(text, LOW_WORDS)) {
            priority = TicketPriority.LOW;
        }
        String sentiment = "neutral";
        int negative = countAny(text, NEGATIVE_WORDS);
        int positive = countAny(text, POSITIVE_WORDS);
        if (negative > positive) {
            sentiment = "negative";
        } else if (positive > negative) {
            sentiment = "positive";
        }
        double topScore = matches.isEmpty() ? 0 : matches.get(0).score();
        double confidence = 0.40 + Math.min(0.25, bestHits * 0.07)
                + Math.min(0.25, topScore * 0.32) + (matches.isEmpty() ? 0 : 0.14);
        if (ticket.description().length() > 120) {
            confidence += 0.02;
        }
        confidence = Math.min(0.96, confidence);

        List<CitationRef> citations = matches.stream()
                .map(match -> new CitationRef(match.articleId(), match.title())).toList();
        String firstName = ticket.requesterName().split(" ")[0];
        StringBuilder summary = new StringBuilder("Likely ").append(category)
                .append(" issue for ").append(ticket.requesterName())
                .append(". Sentiment appears ").append(sentiment)
                .append("; suggested priority ").append(priority.name()).append('.');
        if (!matches.isEmpty()) {
            summary.append(" Closest knowledge-base articles: ")
                    .append(matches.stream().map(KnowledgeMatch::title).collect(java.util.stream.Collectors.joining("; ")))
                    .append('.');
        } else {
            summary.append(" No knowledge-base article matched confidently, so this should be reviewed by a human.");
        }
        String reply;
        if (matches.isEmpty()) {
            reply = "Hi " + firstName + ",\n\nThanks for reaching out. We've received your message and a teammate "
                    + "will follow up shortly with the next steps.\n\nBest,\nDeskPilot Support";
        } else {
            KnowledgeMatch top = matches.get(0);
            reply = "Hi " + firstName + ",\n\nThanks for reaching out. Based on our help centre, this may help:\n\n"
                    + "• " + top.title() + " — " + top.snippet() + "\n\n"
                    + "If that doesn't resolve it, reply to this email and we'll take a closer look.\n\n"
                    + "Best,\nDeskPilot Support";
        }
        boolean needsHuman = confidence < properties.confidenceThreshold() || matches.isEmpty()
                || "general".equals(category);
        return new TriageOutcome(category, priority, sentiment, confidence, summary.toString(), reply,
                citations, needsHuman, "heuristic");
    }

    private boolean containsAny(String text, Set<String> words) {
        return words.stream().anyMatch(text::contains);
    }

    private int countAny(String text, Set<String> words) {
        return (int) words.stream().filter(text::contains).count();
    }

    public record TriageOutcome(String category, TicketPriority priority, String sentiment, double confidence,
                                String summary, String suggestedReply, List<CitationRef> citations,
                                boolean needsHuman, String provider) {
    }
}
