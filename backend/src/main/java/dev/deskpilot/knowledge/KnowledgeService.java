package dev.deskpilot.knowledge;

import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import dev.deskpilot.audit.AuditService;
import dev.deskpilot.knowledge.internal.KnowledgeArticle;
import dev.deskpilot.knowledge.internal.KnowledgeArticleRepository;
import dev.deskpilot.shared.error.ApiException;
import dev.deskpilot.shared.security.AuthUser;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KnowledgeService {

    private static final Set<String> STOPWORDS = Set.of(
            "the", "and", "for", "you", "your", "with", "this", "that", "have", "has", "was", "were",
            "from", "our", "are", "can", "not", "but", "how", "what", "when", "where", "why", "will",
            "would", "could", "should", "about", "into", "after", "before", "them", "they", "their");

    private final KnowledgeArticleRepository repository;
    private final AuditService auditService;

    public KnowledgeService(KnowledgeArticleRepository repository, AuditService auditService) {
        this.repository = repository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<ArticleView> list(UUID tenantId) {
        return repository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream().map(this::toView).toList();
    }

    @Transactional(readOnly = true)
    public ArticleView get(UUID tenantId, UUID id) {
        return toView(require(tenantId, id));
    }

    @Transactional
    public ArticleView create(UUID tenantId, AuthUser actor, ArticleRequest request) {
        Instant now = Instant.now();
        KnowledgeArticle article = new KnowledgeArticle();
        article.setId(UUID.randomUUID());
        article.setTenantId(tenantId);
        article.setTitle(request.title().trim());
        article.setBody(request.body().trim());
        article.setCategory(request.category() == null || request.category().isBlank()
                ? "general" : request.category().trim());
        article.setTags(normalizeTags(request.tags()));
        article.setCreatedAt(now);
        article.setUpdatedAt(now);
        repository.save(article);
        auditService.record(tenantId, actor, "knowledge.created", "article", article.getId().toString(),
                Map.of("title", article.getTitle()));
        return toView(article);
    }

    @Transactional
    public ArticleView update(UUID tenantId, AuthUser actor, UUID id, ArticleRequest request) {
        KnowledgeArticle article = require(tenantId, id);
        article.setTitle(request.title().trim());
        article.setBody(request.body().trim());
        article.setCategory(request.category() == null || request.category().isBlank()
                ? article.getCategory() : request.category().trim());
        article.setTags(normalizeTags(request.tags()));
        article.setUpdatedAt(Instant.now());
        repository.save(article);
        auditService.record(tenantId, actor, "knowledge.updated", "article", id.toString(),
                Map.of("title", article.getTitle()));
        return toView(article);
    }

    @Transactional
    public void delete(UUID tenantId, AuthUser actor, UUID id) {
        KnowledgeArticle article = require(tenantId, id);
        repository.delete(article);
        auditService.record(tenantId, actor, "knowledge.deleted", "article", id.toString(),
                Map.of("title", article.getTitle()));
    }

    /**
     * Lightweight deterministic retrieval. The interface is intentionally the same shape a
     * pgvector-backed retriever would expose, so swapping the implementation is localised.
     */
    @Transactional(readOnly = true)
    public List<KnowledgeMatch> retrieve(UUID tenantId, String query, int limit) {
        Set<String> queryTokens = tokens(query);
        if (queryTokens.isEmpty()) {
            return List.of();
        }
        return repository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(article -> {
                    Set<String> titleTokens = tokens(article.getTitle());
                    Set<String> tagTokens = tokens(article.getTags());
                    Set<String> bodyTokens = tokens(article.getBody());
                    double score = 0;
                    for (String token : queryTokens) {
                        if (titleTokens.contains(token)) {
                            score += 3.0;
                        }
                        if (tagTokens.contains(token)) {
                            score += 2.0;
                        }
                        if (bodyTokens.contains(token)) {
                            score += 1.0;
                        }
                    }
                    double normalized = Math.min(1.0, score / (queryTokens.size() * 5.5));
                    return new KnowledgeMatch(article.getId(), article.getTitle(),
                            snippet(article.getBody(), queryTokens), normalized);
                })
                .filter(match -> match.score() > 0.08)
                .sorted((left, right) -> Double.compare(right.score(), left.score()))
                .limit(Math.max(1, Math.min(limit, 5)))
                .toList();
    }

    private KnowledgeArticle require(UUID tenantId, UUID id) {
        return repository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> ApiException.notFound("Article not found"));
    }

    private Set<String> tokens(String text) {
        if (text == null) {
            return Set.of();
        }
        LinkedHashSet<String> result = new LinkedHashSet<>();
        Arrays.stream(text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+"))
                .filter(token -> token.length() > 2)
                .filter(token -> !STOPWORDS.contains(token))
                .forEach(result::add);
        return new HashSet<>(result);
    }

    private String snippet(String body, Set<String> queryTokens) {
        if (body == null) {
            return "";
        }
        String[] sentences = body.split("(?<=[.!?])\\s+");
        for (String sentence : sentences) {
            Set<String> sentenceTokens = tokens(sentence);
            if (sentenceTokens.stream().anyMatch(queryTokens::contains)) {
                String trimmed = sentence.trim();
                return trimmed.length() > 240 ? trimmed.substring(0, 237) + "…" : trimmed;
            }
        }
        String trimmed = body.trim();
        return trimmed.length() > 240 ? trimmed.substring(0, 237) + "…" : trimmed;
    }

    private String normalizeTags(List<String> tags) {
        if (tags == null) {
            return "";
        }
        return tags.stream().filter(tag -> tag != null && !tag.isBlank())
                .map(tag -> tag.trim().toLowerCase(Locale.ROOT)).distinct().limit(10)
                .collect(java.util.stream.Collectors.joining(","));
    }

    private ArticleView toView(KnowledgeArticle article) {
        return new ArticleView(article.getId(), article.getTitle(), article.getBody(), article.getCategory(),
                article.getTags().isBlank() ? List.of() : List.of(article.getTags().split(",")),
                article.getCreatedAt(), article.getUpdatedAt());
    }

    public record ArticleRequest(
            @NotBlank @Size(max = 300) String title,
            @NotBlank @Size(max = 50_000) String body,
            String category,
            List<String> tags) {
    }

    public record ArticleView(UUID id, String title, String body, String category, List<String> tags,
                              Instant createdAt, Instant updatedAt) {
    }

    public record KnowledgeMatch(UUID articleId, String title, String snippet, double score) {
    }
}
