package dev.deskpilot.support;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.deskpilot.shared.security.RateLimitService;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Shared API-test fixture: two tenants, four users, SLA policies, a knowledge article,
 * and clean tables before every test. Tests drive the real HTTP layer so security,
 * validation, tenant scoping, and after-commit listeners are all exercised.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class ApiTestSupport {

    protected static final String PASSWORD = "Demo123!";
    protected static final String INBOUND_SECRET_A = "test-inbound-secret-a";
    protected static final String INBOUND_SECRET_B = "test-inbound-secret-b";

    private static final List<String> TABLES_IN_DELETE_ORDER = List.of(
            "realtime_events", "outbox_events", "audit_entries", "refresh_tokens", "api_keys",
            "ticket_comments", "tickets", "knowledge_articles", "sla_policies", "users", "tenants");

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    @Autowired
    protected RateLimitService rateLimitService;

    protected UUID tenantA;
    protected UUID tenantB;
    protected UUID adminA;
    protected UUID agentA;
    protected UUID viewerA;
    protected UUID adminB;
    protected UUID articleA;

    protected String adminToken;
    protected String agentToken;
    protected String viewerToken;
    protected String adminBToken;

    @BeforeEach
    void resetFixtures() throws Exception {
        rateLimitService.reset();
        for (String table : TABLES_IN_DELETE_ORDER) {
            jdbc.update("delete from " + table);
        }

        tenantA = UUID.randomUUID();
        tenantB = UUID.randomUUID();
        adminA = UUID.randomUUID();
        agentA = UUID.randomUUID();
        viewerA = UUID.randomUUID();
        adminB = UUID.randomUUID();
        articleA = UUID.randomUUID();
        Instant now = Instant.now();

        insertTenant(tenantA, "Acme Test", "acme-test", INBOUND_SECRET_A, now);
        insertTenant(tenantB, "Beta Test", "beta-test", INBOUND_SECRET_B, now);
        insertUser(adminA, tenantA, "admin@acme.test", "Ada Admin", "ADMIN", now);
        insertUser(agentA, tenantA, "agent@acme.test", "Alex Agent", "AGENT", now);
        insertUser(viewerA, tenantA, "viewer@acme.test", "Vic Viewer", "VIEWER", now);
        insertUser(adminB, tenantB, "admin@beta.test", "Bea Beta", "ADMIN", now);
        insertPolicy(tenantA, now);
        insertPolicy(tenantB, now);
        insertArticle(articleA, tenantA, now);

        adminToken = login("admin@acme.test", "acme-test");
        agentToken = login("agent@acme.test", "acme-test");
        viewerToken = login("viewer@acme.test", "acme-test");
        adminBToken = login("admin@beta.test", "beta-test");
    }

    protected String login(String email, String tenantSlug) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s","tenantSlug":"%s"}
                                """.formatted(email, PASSWORD, tenantSlug)))
                .andExpect(status().isOk())
                .andReturn();
        return json(result).path("accessToken").asText();
    }

    protected MockHttpServletRequestBuilder authed(MockHttpServletRequestBuilder builder, String token) {
        return builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    protected JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    protected JsonNode createTicket(String token, String subject, String description, String priority)
            throws Exception {
        MvcResult result = mockMvc.perform(authed(post("/api/v1/tickets"), token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TicketPayload(
                                subject, description, "requester@example.com", "Test Requester", priority))))
                .andExpect(status().isCreated())
                .andReturn();
        return json(result);
    }

    protected long ticketCount(UUID tenantId) {
        Long count = jdbc.queryForObject("select count(*) from tickets where tenant_id = ?", Long.class, tenantId);
        return count == null ? 0 : count;
    }

    private void insertTenant(UUID id, String name, String slug, String secret, Instant now) {
        jdbc.update("""
                insert into tenants (id, name, slug, plan, timezone, inbound_secret, created_at)
                values (?, ?, ?, ?, ?, ?, ?)
                """, id, name, slug, "pro", "UTC", secret, Timestamp.from(now));
    }

    private void insertUser(UUID id, UUID tenantId, String email, String name, String role, Instant now) {
        jdbc.update("""
                insert into users (id, tenant_id, email, password_hash, display_name, role, active,
                                   totp_enabled, created_at)
                values (?, ?, ?, ?, ?, ?, true, false, ?)
                """, id, tenantId, email, passwordEncoder.encode(PASSWORD), name, role, Timestamp.from(now));
    }

    private void insertPolicy(UUID tenantId, Instant now) {
        jdbc.update("""
                insert into sla_policies (id, tenant_id, name, priority, first_response_minutes,
                                          resolution_minutes, timezone, workday_start, workday_end,
                                          workdays, created_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, UUID.randomUUID(), tenantId, "Standard coverage", "NORMAL", 60, 480, "UTC",
                0, 23, "MON,TUE,WED,THU,FRI,SAT,SUN", Timestamp.from(now));
    }

    private void insertArticle(UUID id, UUID tenantId, Instant now) {
        jdbc.update("""
                insert into knowledge_articles (id, tenant_id, title, body, category, tags, created_at, updated_at)
                values (?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId,
                "Resetting a forgotten password",
                "If a customer cannot sign in, send a password reset link from the account settings page. "
                        + "The reset link expires after one hour. Check spam folders and confirm the email address.",
                "account", "password, reset, login, sign in", Timestamp.from(now), Timestamp.from(now));
    }

    protected record TicketPayload(String subject, String description, String requesterEmail,
                                   String requesterName, String priority) {
    }
}
