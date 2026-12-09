package dev.deskpilot.bootstrap;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.deskpilot.tickets.TicketPriority;
import dev.deskpilot.tickets.TicketSource;
import dev.deskpilot.tickets.TicketStatus;
import dev.deskpilot.tickets.TriageStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds a realistic demo workspace on first boot. Raw JDBC is deliberate: the seeder is a
 * boundary adapter and should not pull domain repositories across module boundaries.
 */
@Component
@ConditionalOnProperty(name = "deskpilot.seed.enabled", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private static final UUID TENANT_ID = UUID.fromString("a0000000-0000-0000-0000-000000000001");
    private static final UUID ADMIN_ID = UUID.fromString("b0000000-0000-0000-0000-000000000001");
    private static final UUID MAYA_ID = UUID.fromString("b0000000-0000-0000-0000-000000000002");
    private static final UUID LEO_ID = UUID.fromString("b0000000-0000-0000-0000-000000000003");
    private static final UUID VIEWER_ID = UUID.fromString("b0000000-0000-0000-0000-000000000004");
    private static final UUID URGENT_POLICY = UUID.fromString("c0000000-0000-0000-0000-000000000001");
    private static final UUID HIGH_POLICY = UUID.fromString("c0000000-0000-0000-0000-000000000002");
    private static final UUID NORMAL_POLICY = UUID.fromString("c0000000-0000-0000-0000-000000000003");
    private static final UUID LOW_POLICY = UUID.fromString("c0000000-0000-0000-0000-000000000004");
    private static final Map<Integer, UUID> ARTICLE_IDS = Map.of(
            1, UUID.fromString("d0000000-0000-0000-0000-000000000001"),
            2, UUID.fromString("d0000000-0000-0000-0000-000000000002"),
            3, UUID.fromString("d0000000-0000-0000-0000-000000000003"),
            4, UUID.fromString("d0000000-0000-0000-0000-000000000004"),
            5, UUID.fromString("d0000000-0000-0000-0000-000000000005"),
            6, UUID.fromString("d0000000-0000-0000-0000-000000000006"),
            7, UUID.fromString("d0000000-0000-0000-0000-000000000007"),
            8, UUID.fromString("d0000000-0000-0000-0000-000000000008"),
            9, UUID.fromString("d0000000-0000-0000-0000-000000000009"),
            10, UUID.fromString("d0000000-0000-0000-0000-000000000010"));

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final PasswordEncoder passwordEncoder;
    private final boolean enabled;

    public DemoDataSeeder(JdbcTemplate jdbc, ObjectMapper objectMapper, PasswordEncoder passwordEncoder,
                          @Value("${deskpilot.seed.enabled:true}") boolean enabled) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.passwordEncoder = passwordEncoder;
        this.enabled = enabled;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!enabled) {
            return;
        }
        Integer tenants = jdbc.queryForObject("select count(*) from tenants", Integer.class);
        if (tenants != null && tenants > 0) {
            return;
        }
        Instant now = Instant.now();
        seedTenant(now);
        seedUsers(now);
        seedPolicies(now);
        seedArticles(now);
        seedTickets(now);
        log.info("Seeded demo workspace 'demo' with demo login admin@deskpilot.dev / Demo123!");
    }

    private void seedTenant(Instant now) {
        jdbc.update("""
                insert into tenants (id, name, slug, plan, timezone, inbound_secret, created_at)
                values (cast(? as uuid), ?, ?, ?, ?, ?, cast(? as timestamp with time zone))
                """, TENANT_ID.toString(), "Acme Cloud", "demo", "growth", "Asia/Kolkata",
                "demo-inbound-secret", Timestamp.from(now.minus(Duration.ofDays(90))));
    }

    private void seedUsers(Instant now) {
        String hash = passwordEncoder.encode("Demo123!");
        insertUser(ADMIN_ID, "admin@deskpilot.dev", "Manjunath Desai", "ADMIN", hash, now);
        insertUser(MAYA_ID, "maya@deskpilot.dev", "Maya Iyer", "AGENT", hash, now);
        insertUser(LEO_ID, "leo@deskpilot.dev", "Leo Fernandes", "AGENT", hash, now);
        insertUser(VIEWER_ID, "viewer@deskpilot.dev", "Nina Rao", "VIEWER", hash, now);
    }

    private void insertUser(UUID id, String email, String name, String role, String hash, Instant now) {
        jdbc.update("""
                insert into users (id, tenant_id, email, password_hash, display_name, role, active,
                                   totp_secret, totp_enabled, created_at)
                values (cast(? as uuid), cast(? as uuid), ?, ?, ?, ?, true, null, false,
                        cast(? as timestamp with time zone))
                """, id.toString(), TENANT_ID.toString(), email, hash, name, role,
                Timestamp.from(now.minus(Duration.ofDays(80))));
    }

    private void seedPolicies(Instant now) {
        insertPolicy(URGENT_POLICY, "Urgent · premium support", TicketPriority.URGENT, 15, 240, now);
        insertPolicy(HIGH_POLICY, "High · priority support", TicketPriority.HIGH, 60, 480, now);
        insertPolicy(NORMAL_POLICY, "Normal · standard support", TicketPriority.NORMAL, 240, 1440, now);
        insertPolicy(LOW_POLICY, "Low · standard support", TicketPriority.LOW, 480, 2880, now);
    }

    private void insertPolicy(UUID id, String name, TicketPriority priority, int first, int resolution,
                              Instant now) {
        jdbc.update("""
                insert into sla_policies (id, tenant_id, name, priority, first_response_minutes,
                    resolution_minutes, timezone, workday_start, workday_end, workdays, created_at)
                values (cast(? as uuid), cast(? as uuid), ?, ?, ?, ?, ?, 9, 18, 'MON,TUE,WED,THU,FRI',
                        cast(? as timestamp with time zone))
                """, id.toString(), TENANT_ID.toString(), name, priority.name(), first, resolution,
                "Asia/Kolkata", Timestamp.from(now.minus(Duration.ofDays(80))));
    }

    private void seedArticles(Instant now) {
        insertArticle(1, "Refunds and cancellation policy",
                "Refunds are available within 30 days of a charge. We return the payment to the original card, "
                        + "and banks usually post refunds within 5 to 10 business days. Cancelling a subscription "
                        + "stops future renewals but does not automatically refund the current period. To request "
                        + "a refund, reply with the invoice number and the last four digits of the card.",
                "billing", "refund,policy,invoice,cancellation", now);
        insertArticle(2, "Why was I charged twice?",
                "A duplicate charge usually means two active subscriptions or a retried payment. Check Billing > "
                        + "Invoices for two line items. If both invoices are paid, we refund the duplicate charge to "
                        + "the original payment method within 5 business days. Our billing team can trace the "
                        + "payment reference if the refund has not arrived after 10 days.",
                "billing", "duplicate,charge,payment,invoice", now);
        insertArticle(3, "Reset your password or unlock your account",
                "Use the Forgot password link on the sign-in page. The reset email expires after 30 minutes. If "
                        + "your account is locked after several attempts, an admin can unlock it from Settings > "
                        + "Team, or you can wait 15 minutes. Passwords must be at least 10 characters and cannot "
                        + "reuse the previous three passwords.",
                "account", "password,reset,locked,login", now);
        insertArticle(4, "Configure SSO with Okta or Entra ID",
                "In Settings > Authentication choose SAML, then copy the ACS URL and entity ID into your identity "
                        + "provider. Upload the IdP metadata and map email to the NameID claim. A redirect loop "
                        + "usually means the ACS URL is wrong or the signing certificate is stale. After saving "
                        + "metadata, sign in from a private window before enforcing SSO for everyone.",
                "account", "sso,saml,okta,sso,login", now);
        insertArticle(5, "API rate limits and retry guidance",
                "The public API allows 120 requests per minute per key. A 429 response includes Retry-After in "
                        + "seconds. Use exponential backoff with jitter and cap retries at five. Bulk catalogue "
                        + "imports should use the batch endpoint, which accepts up to 100 records per request. "
                        + "Rate limits are enforced per API key and per workspace.",
                "technical", "api,rate-limit,429,retry,integration", now);
        insertArticle(6, "Export ticket history and attachments",
                "Admins can export CSV or JSON from Settings > Data. Select a date range of up to 12 months. "
                        + "The export includes tickets, comments, tags and attachment links; attachment files are "
                        + "delivered in a signed ZIP after the job completes. Large exports appear in the export "
                        + "history and expire after seven days.",
                "data", "export,csv,download,history,attachments", now);
        insertArticle(7, "Delete a workspace and erase personal data",
                "Workspace deletion is permanent and requires the owner to type the workspace slug. For GDPR "
                        + "erasure of one customer, remove their tickets and comments individually or use the "
                        + "privacy API with the customer email. Deletion jobs complete within 24 hours, and audit "
                        + "metadata is retained without personal content for 90 days.",
                "data", "gdpr,delete,privacy,erasure,retention", now);
        insertArticle(8, "Track a delayed or missing delivery",
                "Tracking can take 24 hours to update after dispatch. If the tracking page has not changed for "
                        + "four days, contact the courier with the order number. If the package is marked delivered "
                        + "but missing, check the property and neighbours first, then reply within 14 days so we can "
                        + "open a carrier trace or reship the order.",
                "shipping", "delivery,tracking,missing,order,courier", now);
        insertArticle(9, "Change plans and billing frequency",
                "Upgrade or downgrade from Billing > Plan. Seat changes are prorated immediately. Switching from "
                        + "monthly to annual billing takes effect at the next renewal unless you request an early "
                        + "switch; in that case we credit the unused monthly period. Annual plans include two "
                        + "months free compared with monthly billing.",
                "billing", "plan,annual,billing,upgrade,subscription", now);
        insertArticle(10, "Webhook retries, signatures and idempotency",
                "Webhook deliveries are retried up to eight times with exponential backoff. Each attempt includes "
                        + "the same event id and a fresh signature, so always verify the timestamp and HMAC over the "
                        + "raw body. Consumers must be idempotent on the event id to avoid duplicate comments. "
                        + "Rotating a signing secret immediately invalidates old signatures; keep both secrets active "
                        + "for 24 hours during rotation.",
                "technical", "webhook,hmac,signature,retry,idempotency", now);
    }

    private void insertArticle(int index, String title, String body, String category, String tags, Instant now) {
        Instant created = now.minus(Duration.ofDays(45L - index));
        jdbc.update("""
                insert into knowledge_articles (id, tenant_id, title, body, category, tags, embedding,
                                                created_at, updated_at)
                values (cast(? as uuid), cast(? as uuid), ?, ?, ?, ?, null,
                        cast(? as timestamp with time zone), cast(? as timestamp with time zone))
                """, ARTICLE_IDS.get(index).toString(), TENANT_ID.toString(), title, body, category, tags,
                Timestamp.from(created), Timestamp.from(created.plus(Duration.ofDays(2))));
    }

    private void seedTickets(Instant now) {
        List<CaseTemplate> templates = templates();
        List<Requester> requesters = requesters();
        Map<TicketPriority, Policy> policies = Map.of(
                TicketPriority.URGENT, new Policy(URGENT_POLICY, 15, 240),
                TicketPriority.HIGH, new Policy(HIGH_POLICY, 60, 480),
                TicketPriority.NORMAL, new Policy(NORMAL_POLICY, 240, 1440),
                TicketPriority.LOW, new Policy(LOW_POLICY, 480, 2880));
        Map<String, List<ArticleRef>> citationsByCategory = citations();

        for (int i = 54; i >= 0; i--) {
            CaseTemplate template = templates.get(i % templates.size());
            Requester requester = requesters.get(i % requesters.size());
            int n = 1000 + i;
            String subject = template.subject().replace("{n}", String.valueOf(n));
            String description = template.description().replace("{n}", String.valueOf(n));
            TicketStatus status;
            if (i < 6) {
                status = TicketStatus.OPEN;
            } else if (i < 14) {
                status = TicketStatus.PENDING;
            } else if (i < 42) {
                status = TicketStatus.RESOLVED;
            } else {
                status = TicketStatus.CLOSED;
            }
            TicketPriority priority = i % 13 == 0 ? TicketPriority.URGENT
                    : i % 5 == 0 ? TicketPriority.HIGH
                    : i % 11 == 0 ? TicketPriority.LOW : TicketPriority.NORMAL;
            Policy policy = policies.get(priority);
            Instant created;
            if (i < 6) {
                // Fresh work that is still inside its first-response and resolution windows.
                created = now.minus(Duration.ofMinutes(30L + i * 80L));
            } else if (i < 10) {
                // Yesterday's conversations, still healthy against the 24-hour normal SLA.
                created = now.minus(Duration.ofMinutes(840L + (i - 6) * 150L));
            } else if (i < 14) {
                // A small, realistic backlog that has aged past its resolution target.
                created = now.minus(Duration.ofHours(48L + (i - 10) * 22L));
            } else {
                created = now.minus(Duration.ofHours(126L + (i - 14) * 8L));
            }
            Instant firstDue = created.plus(Duration.ofMinutes(policy.firstMinutes()));
            Instant resolutionDue = created.plus(Duration.ofMinutes(policy.resolutionMinutes()));
            UUID assignee = null;
            if (i != 1 && i != 2) {
                assignee = i % 2 == 0 ? MAYA_ID : LEO_ID;
            }
            Instant firstResponded = null;
            if (assignee != null) {
                double fraction = i > 0 && i % 19 == 0 ? 1.15 : 0.18 + (i % 4) * 0.11;
                firstResponded = created.plus(Duration.ofMinutes((long) (policy.firstMinutes() * fraction)));
                if (firstResponded.isAfter(now)) {
                    firstResponded = now.minus(Duration.ofMinutes(5));
                }
            }
            Instant resolved = null;
            Instant closed = null;
            if (status == TicketStatus.RESOLVED || status == TicketStatus.CLOSED) {
                double fraction = i % 17 == 0 ? 1.18 : 0.55 + (i % 3) * 0.12;
                resolved = created.plus(Duration.ofMinutes((long) (policy.resolutionMinutes() * fraction)));
                if (resolved.isAfter(now)) {
                    resolved = now.minus(Duration.ofMinutes(30));
                }
                if (firstResponded == null || firstResponded.isAfter(resolved)) {
                    firstResponded = created.plus(Duration.ofMinutes(Math.min(policy.firstMinutes(), 10)));
                }
                if (status == TicketStatus.CLOSED) {
                    closed = resolved.plus(Duration.ofHours(2));
                }
            }
            boolean active = status == TicketStatus.OPEN || status == TicketStatus.PENDING;
            boolean firstBreached = firstResponded == null
                    ? active && now.isAfter(firstDue)
                    : firstResponded.isAfter(firstDue);
            boolean resolutionBreached = resolved == null
                    ? active && now.isAfter(resolutionDue)
                    : resolved.isAfter(resolutionDue);

            TriageStatus triage = i % 9 == 0 ? TriageStatus.PENDING
                    : i % 6 == 0 ? TriageStatus.NEEDS_REVIEW : TriageStatus.TRIAGED;
            List<ArticleRef> citations = citationsByCategory.getOrDefault(template.category(), List.of());
            if (triage == TriageStatus.TRIAGED && citations.isEmpty()) {
                triage = TriageStatus.NEEDS_REVIEW;
            }
            Double confidence = triage == TriageStatus.PENDING ? null
                    : triage == TriageStatus.NEEDS_REVIEW ? 0.58 + (i % 4) * 0.022
                    : Math.min(0.96, 0.80 + (i % 10) * 0.015);
            String summary = triage == TriageStatus.PENDING ? null
                    : "Likely " + template.category().replace('_', ' ') + " issue. "
                    + "Customer says: " + shorten(description) + " Suggested priority " + priority.name() + ".";
            String reply = triage == TriageStatus.PENDING ? null
                    : "Hi " + firstName(requester.name()) + ",\n\nThanks for reaching out. "
                    + (citations.isEmpty() ? "A teammate will follow up shortly with the next steps."
                    : "Based on our help centre, \"" + citations.get(0).title() + "\" should help. "
                    + "If it doesn't, reply to this email and we'll take a closer look.")
                    + "\n\nBest,\nDeskPilot Support";
            String citationsJson = json(citations);
            String sentiment = priority == TicketPriority.URGENT || priority == TicketPriority.HIGH
                    ? "negative" : i % 17 == 0 ? "positive" : "neutral";
            Instant updated = resolved != null ? resolved : firstResponded != null ? firstResponded : created;

            SeedTicket ticket = new SeedTicket(UUID.randomUUID(), subject, description, status, priority,
                    template.category(), sentiment, requester.email(), requester.name(), assignee,
                    template.tags(), i % 17 == 0 ? TicketSource.MANUAL : TicketSource.EMAIL,
                    "seed-mail-" + i + "@deskpilot.dev", policy.id(), created, firstDue, resolutionDue,
                    firstResponded, resolved, closed, firstBreached, resolutionBreached, triage, confidence,
                    summary, reply, citationsJson, updated);
            insertTicket(ticket);
            insertComments(ticket, requester, citationsJson, citations, updated);
            insertAudit(ticket, requester, now);
        }
    }

    private void insertTicket(SeedTicket t) {
        jdbc.update("""
                insert into tickets (id, tenant_id, subject, description, status, priority, category, sentiment,
                    requester_email, requester_name, assignee_id, tags, source, message_id, sla_policy_id,
                    first_response_due_at, resolution_due_at, first_responded_at, resolved_at, closed_at,
                    first_response_breached, resolution_breached, triage_status, ai_confidence, ai_summary,
                    ai_suggested_reply, ai_citations, created_at, updated_at, version)
                values (cast(? as uuid), cast(? as uuid), ?, ?, ?, ?, ?, ?, ?, ?, cast(? as uuid), ?, ?, ?,
                        cast(? as uuid), cast(? as timestamp with time zone), cast(? as timestamp with time zone),
                        cast(? as timestamp with time zone), cast(? as timestamp with time zone),
                        cast(? as timestamp with time zone), ?, ?, ?, cast(? as double precision), ?, ?,
                        cast(? as text), cast(? as timestamp with time zone), cast(? as timestamp with time zone), ?)
                """,
                t.id().toString(), TENANT_ID.toString(), t.subject(), t.description(), t.status().name(),
                t.priority().name(), t.category(), t.sentiment(), t.requesterEmail(), t.requesterName(),
                t.assigneeId() == null ? null : t.assigneeId().toString(), t.tags(), t.source().name(),
                t.messageId(), t.policyId().toString(), ts(t.firstDue()), ts(t.resolutionDue()),
                ts(t.firstRespondedAt()), ts(t.resolvedAt()), ts(t.closedAt()), t.firstBreached(),
                t.resolutionBreached(), t.triage().name(), t.confidence(), t.summary(), t.reply(),
                t.citationsJson(), ts(t.createdAt()), ts(t.updatedAt()), 0L);
    }

    private void insertComments(SeedTicket ticket, Requester requester, String citationsJson,
                                List<ArticleRef> citations, Instant updated) {
        UUID customerComment = UUID.randomUUID();
        jdbc.update("""
                insert into ticket_comments (id, tenant_id, ticket_id, author_type, author_id, author_name,
                    body, internal, citations, created_at)
                values (cast(? as uuid), cast(? as uuid), cast(? as uuid), 'CUSTOMER', null, ?, ?, false, null,
                        cast(? as timestamp with time zone))
                """, customerComment.toString(), TENANT_ID.toString(), ticket.id().toString(),
                requester.name(), ticket.description(), ts(ticket.createdAt()));

        if (ticket.triage() == TriageStatus.TRIAGED || ticket.triage() == TriageStatus.NEEDS_REVIEW) {
            String body = "AI triage complete · " + ticket.category() + " · " + ticket.priority().name()
                    + "\n" + ticket.summary();
            if (!citations.isEmpty()) {
                body += "\n\nSources: " + citations.stream().map(ArticleRef::title)
                        .collect(java.util.stream.Collectors.joining("; "));
            }
            jdbc.update("""
                    insert into ticket_comments (id, tenant_id, ticket_id, author_type, author_id, author_name,
                        body, internal, citations, created_at)
                    values (cast(? as uuid), cast(? as uuid), cast(? as uuid), 'AI', null, 'DeskPilot AI', ?, true, ?,
                            cast(? as timestamp with time zone))
                    """, UUID.randomUUID().toString(), TENANT_ID.toString(), ticket.id().toString(), body,
                    citationsJson, ts(ticket.createdAt().plus(Duration.ofMinutes(2))));
        }
        if (ticket.firstRespondedAt() != null) {
            String agentName = ticket.assigneeId() != null && ticket.assigneeId().equals(MAYA_ID)
                    ? "Maya Iyer" : "Leo Fernandes";
            String body = "Hi " + firstName(requester.name()) + ",\n\nThanks for the details. "
                    + "I'm checking this now and will update you shortly.\n\n— " + agentName;
            jdbc.update("""
                    insert into ticket_comments (id, tenant_id, ticket_id, author_type, author_id, author_name,
                        body, internal, citations, created_at)
                    values (cast(? as uuid), cast(? as uuid), cast(? as uuid), 'AGENT', cast(? as uuid), ?, ?, false,
                            null, cast(? as timestamp with time zone))
                    """, UUID.randomUUID().toString(), TENANT_ID.toString(), ticket.id().toString(),
                    ticket.assigneeId() == null ? ADMIN_ID.toString() : ticket.assigneeId().toString(),
                    agentName, body, ts(ticket.firstRespondedAt()));
        }
        if (ticket.resolvedAt() != null && ticket.id().getLeastSignificantBits() % 4 == 0) {
            Instant noteAt = ticket.resolvedAt().minus(Duration.ofMinutes(45));
            if (noteAt.isBefore(ticket.createdAt())) {
                noteAt = ticket.createdAt().plus(Duration.ofMinutes(30));
            }
            jdbc.update("""
                    insert into ticket_comments (id, tenant_id, ticket_id, author_type, author_id, author_name,
                        body, internal, citations, created_at)
                    values (cast(? as uuid), cast(? as uuid), cast(? as uuid), 'AGENT', cast(? as uuid), ?, ?, true,
                            null, cast(? as timestamp with time zone))
                    """, UUID.randomUUID().toString(), TENANT_ID.toString(), ticket.id().toString(),
                    ADMIN_ID.toString(), "Manjunath Desai",
                    "Root cause confirmed and documented. Closing after the customer confirmed the fix.",
                    ts(noteAt));
        }
    }

    private void insertAudit(SeedTicket ticket, Requester requester, Instant now) {
        insertAudit(UUID.randomUUID(), "ticket.created", "ticket", ticket.id().toString(),
                "system@deskpilot", "{\"source\":\"" + ticket.source().name() + "\"}", ticket.createdAt());
        if (ticket.firstRespondedAt() != null) {
            insertAudit(UUID.randomUUID(), "ticket.replied", "ticket", ticket.id().toString(),
                    "maya@deskpilot.dev", "{\"internal\":false}", ticket.firstRespondedAt());
        }
        if (ticket.firstBreached() || ticket.resolutionBreached()) {
            insertAudit(UUID.randomUUID(), "sla.breached", "ticket", ticket.id().toString(),
                    "system@deskpilot", "{\"ticket\":\"" + ticket.subject().replace("\"", "'") + "\"}",
                    ticket.updatedAt());
        }
    }

    private void insertAudit(UUID id, String action, String entityType, String entityId, String actor,
                             String diff, Instant at) {
        jdbc.update("""
                insert into audit_entries (id, tenant_id, actor_id, actor_email, action_name, entity_type,
                    entity_id, diff_json, created_at)
                values (cast(? as uuid), cast(? as uuid), null, ?, ?, ?, ?, ?, cast(? as timestamp with time zone))
                """, id.toString(), TENANT_ID.toString(), actor, action, entityType, entityId, diff, ts(at));
    }

    private String json(List<ArticleRef> citations) {
        List<Map<String, String>> payload = citations.stream()
                .map(citation -> Map.of("articleId", citation.id().toString(), "title", citation.title()))
                .toList();
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception ex) {
            return "[]";
        }
    }

    private Map<String, List<ArticleRef>> citations() {
        Map<String, List<ArticleRef>> map = new HashMap<>();
        map.put("billing", List.of(
                new ArticleRef(ARTICLE_IDS.get(1), "Refunds and cancellation policy"),
                new ArticleRef(ARTICLE_IDS.get(2), "Why was I charged twice?")));
        map.put("account", List.of(
                new ArticleRef(ARTICLE_IDS.get(3), "Reset your password or unlock your account"),
                new ArticleRef(ARTICLE_IDS.get(4), "Configure SSO with Okta or Entra ID")));
        map.put("technical", List.of(
                new ArticleRef(ARTICLE_IDS.get(5), "API rate limits and retry guidance"),
                new ArticleRef(ARTICLE_IDS.get(10), "Webhook retries, signatures and idempotency")));
        map.put("shipping", List.of(
                new ArticleRef(ARTICLE_IDS.get(8), "Track a delayed or missing delivery")));
        map.put("data", List.of(
                new ArticleRef(ARTICLE_IDS.get(6), "Export ticket history and attachments"),
                new ArticleRef(ARTICLE_IDS.get(7), "Delete a workspace and erase personal data")));
        map.put("feature_request", List.of());
        map.put("general", List.of());
        return map;
    }

    private List<CaseTemplate> templates() {
        return List.of(
                new CaseTemplate("Refund for order #{n}",
                        "Hi, I was charged twice for order #{n} and only received one item. Please refund the duplicate charge to my card. It has been five days.",
                        "billing", "refund,order"),
                new CaseTemplate("Charged twice for the Growth plan",
                        "Our card was charged twice this month for the Growth subscription. The invoice shows two line items. Can you check and refund the extra payment?",
                        "billing", "billing,subscription"),
                new CaseTemplate("Cannot log in after password reset",
                        "I reset my password but the new password is rejected at sign in. I have tried two browsers and cleared cookies.",
                        "account", "login,password"),
                new CaseTemplate("SSO login loops on Okta",
                        "Our Okta SSO app redirects back to the login page forever. The SAML response looks valid. This is blocking the whole team.",
                        "account", "sso,login"),
                new CaseTemplate("API returns 429 during catalogue import",
                        "Our integration receives 429 responses when importing the catalogue. We need the limits and the recommended retry strategy.",
                        "technical", "api,rate-limit"),
                new CaseTemplate("Export 12 months of ticket history",
                        "How do I export all tickets and comments from the last 12 months? Legal needs a CSV archive with attachments.",
                        "data", "export,data"),
                new CaseTemplate("Delete our workspace and all customer data",
                        "Please permanently delete the workspace and all customer data under our GDPR request. Confirm when the deletion is complete.",
                        "data", "gdpr,deletion"),
                new CaseTemplate("Where is order #{n}?",
                        "The tracking page has not moved for four days and order #{n} was meant to arrive on Monday. Can you check with the courier?",
                        "shipping", "delivery,tracking"),
                new CaseTemplate("Switch to annual billing",
                        "We would like to move from monthly to annual billing and keep the same seat count. What will the next invoice look like?",
                        "billing", "billing,plans"),
                new CaseTemplate("Webhook signatures fail after key rotation",
                        "After rotating our signing secret, every webhook fails signature verification. We followed the docs but the HMAC does not match.",
                        "technical", "webhooks,api"),
                new CaseTemplate("Invite email never arrives",
                        "I invited a teammate three hours ago and they still have not received the invitation. Spam folder is empty. Please resend it.",
                        "account", "invite,email"),
                new CaseTemplate("Billing address is wrong on invoices",
                        "Our invoices show the old office address. I updated the company profile but new invoices still use the old details.",
                        "billing", "billing,invoice"),
                new CaseTemplate("Ticket list is slow in the dashboard",
                        "The ticket list takes 8-10 seconds to load and sometimes times out. It started after we crossed 10,000 tickets.",
                        "technical", "performance,ui"),
                new CaseTemplate("GDPR deletion request for one customer",
                        "A customer asked us to erase their personal data. We need the exact steps to remove their tickets and comments without deleting other records.",
                        "data", "gdpr,privacy"),
                new CaseTemplate("Feature request: saved views",
                        "Could we save filter combinations as shared views? Our triage team switches between urgent-unassigned and my-open views all day.",
                        "feature_request", "feature,views"),
                new CaseTemplate("Refund still missing after 8 days",
                        "You approved a refund eight days ago but it is still not on my statement. The reference is RF-{n}. Can you trace it?",
                        "billing", "refund,payment"),
                new CaseTemplate("Two-factor code is rejected",
                        "My authenticator code is always rejected even though the clock is synced. I am locked out of the admin account.",
                        "account", "2fa,login"),
                new CaseTemplate("Webhook retries create duplicate comments",
                        "When our webhook times out, DeskPilot retries and the same comment is added twice. Can you make retries idempotent?",
                        "technical", "webhooks,duplicates"),
                new CaseTemplate("Delayed delivery for order #{n}",
                        "Order #{n} was due two days ago and the courier tracking has not updated. Can you open a trace and let me know whether to reship?",
                        "shipping", "delivery,order"),
                new CaseTemplate("Need a data retention policy",
                        "We are preparing for an audit and need to know how long closed tickets and audit logs are retained. Can we configure a custom retention period?",
                        "data", "retention,audit"));
    }

    private List<Requester> requesters() {
        return List.of(
                new Requester("Priya Raman", "priya.raman@example.com"),
                new Requester("Daniel Kim", "daniel.kim@example.com"),
                new Requester("Aisha Khan", "aisha.khan@example.com"),
                new Requester("Marcus Lee", "marcus.lee@example.com"),
                new Requester("Sofia Alvarez", "sofia.alvarez@example.com"),
                new Requester("Noah Williams", "noah.williams@example.com"),
                new Requester("Emma Brown", "emma.brown@example.com"),
                new Requester("Ravi Patel", "ravi.patel@example.com"),
                new Requester("Hannah Schmidt", "hannah.schmidt@example.com"),
                new Requester("Tom Becker", "tom.becker@example.com"),
                new Requester("Lena Fischer", "lena.fischer@example.com"),
                new Requester("Omar Haddad", "omar.haddad@example.com"),
                new Requester("Grace Chen", "grace.chen@example.com"),
                new Requester("Julien Moreau", "julien.moreau@example.com"),
                new Requester("Kabir Singh", "kabir.singh@example.com"));
    }

    private Timestamp ts(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private String firstName(String name) {
        return name == null ? "there" : name.split(" ")[0];
    }

    private String shorten(String text) {
        if (text == null) {
            return "";
        }
        String flat = text.replace('\n', ' ').trim();
        return flat.length() > 110 ? flat.substring(0, 107) + "…" : flat;
    }

    private record Requester(String name, String email) {
    }

    private record Policy(UUID id, int firstMinutes, int resolutionMinutes) {
    }

    private record ArticleRef(UUID id, String title) {
    }

    private record CaseTemplate(String subject, String description, String category, String tags) {
    }

    private record SeedTicket(UUID id, String subject, String description, TicketStatus status,
                              TicketPriority priority, String category, String sentiment, String requesterEmail,
                              String requesterName, UUID assigneeId, String tags, TicketSource source,
                              String messageId, UUID policyId, Instant createdAt, Instant firstDue,
                              Instant resolutionDue, Instant firstRespondedAt, Instant resolvedAt,
                              Instant closedAt, boolean firstBreached, boolean resolutionBreached,
                              TriageStatus triage, Double confidence, String summary, String reply,
                              String citationsJson, Instant updatedAt) {
    }
}
