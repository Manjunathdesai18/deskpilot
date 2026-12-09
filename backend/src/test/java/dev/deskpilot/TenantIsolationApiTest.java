package dev.deskpilot;

import com.fasterxml.jackson.databind.JsonNode;
import dev.deskpilot.support.ApiTestSupport;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TenantIsolationApiTest extends ApiTestSupport {

    @Test
    void crossTenantTicketAccessLooksLikeANotFound() throws Exception {
        JsonNode created = createTicket(adminToken, "Acme-only incident",
                "This conversation belongs to Acme and must never leak to Beta.", "NORMAL");
        String acmeTicketId = created.path("ticket").path("id").asText();

        mockMvc.perform(authed(get("/api/v1/tickets/" + acmeTicketId), adminBToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(authed(post("/api/v1/tickets/" + acmeTicketId + "/reply"), adminBToken)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"body":"Cross-tenant reply attempt.","internal":false}
                                """))
                .andExpect(status().isNotFound());

        mockMvc.perform(authed(patch("/api/v1/tickets/" + acmeTicketId), adminBToken)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"status":"CLOSED"}
                                """))
                .andExpect(status().isNotFound());
    }

    @Test
    void listsNeverMixTenants() throws Exception {
        createTicket(adminToken, "Acme conversation",
                "A ticket that exists only in the Acme workspace.", "NORMAL");
        JsonNode beta = createTicket(adminBToken, "Beta conversation",
                "A ticket that exists only in the Beta workspace.", "NORMAL");
        String betaTicketId = beta.path("ticket").path("id").asText();

        mockMvc.perform(authed(get("/api/v1/tickets?limit=50"), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].subject").value("Acme conversation"));

        mockMvc.perform(authed(get("/api/v1/tickets?limit=50"), adminBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(betaTicketId))
                .andExpect(jsonPath("$.items[0].subject").value("Beta conversation"));
    }

    @Test
    void knowledgeAndTeamEndpointsRespectTheTenantBoundary() throws Exception {
        mockMvc.perform(authed(get("/api/v1/knowledge"), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("Resetting a forgotten password"));

        mockMvc.perform(authed(get("/api/v1/knowledge"), adminBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(authed(get("/api/v1/users"), adminBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].email").value("admin@beta.test"));
    }

    @Test
    void inboundWebhookSecretCannotBeUsedForAnotherTenant() throws Exception {
        mockMvc.perform(post("/api/v1/inbound/email")
                        .header("X-Inbound-Secret", INBOUND_SECRET_A)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"tenantSlug":"beta-test","from":"intruder@example.com",
                                 "subject":"Wrong secret","body":"This must be rejected.","messageId":"cross-1"}
                                """))
                .andExpect(status().isUnauthorized());

        assertThat(ticketCount(tenantB)).isZero();
    }
}
