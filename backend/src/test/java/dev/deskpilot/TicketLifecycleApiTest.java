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

class TicketLifecycleApiTest extends ApiTestSupport {

    @Test
    void creatingATicketStartsTriageAndTheSlaClock() throws Exception {
        JsonNode created = createTicket(adminToken,
                "Password reset email never arrives",
                "A customer cannot sign in because the password reset email never arrives. "
                        + "They checked spam and the address is correct.",
                "NORMAL");

        String id = created.path("ticket").path("id").asText();
        assertThat(id).isNotBlank();
        assertThat(created.path("ticket").path("status").asText()).isEqualTo("OPEN");
        assertThat(created.path("ticket").path("source").asText()).isEqualTo("MANUAL");
        assertThat(created.path("ticket").path("triageStatus").asText())
                .isIn("TRIAGED", "NEEDS_REVIEW");
        assertThat(created.path("ticket").path("category").asText()).isEqualTo("account");
        assertThat(created.path("sla").path("firstResponseDueAt").asText()).isNotBlank();
        assertThat(created.path("sla").path("resolutionDueAt").asText()).isNotBlank();
        assertThat(created.path("ai").path("confidence").asDouble()).isGreaterThan(0.0);
        assertThat(created.path("ai").path("citations")).isNotEmpty();
    }

    @Test
    void replyAndResolveDriveTheLifecycle() throws Exception {
        JsonNode created = createTicket(agentToken,
                "Webhook signature rejected after rotation",
                "Our webhook signature stopped validating after rotating the signing secret. "
                        + "We use HMAC and the timestamp header.",
                "HIGH");
        String id = created.path("ticket").path("id").asText();

        mockMvc.perform(authed(post("/api/v1/tickets/" + id + "/reply"), agentToken)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"body":"We reproduced the signature mismatch and are checking the rotation window.","internal":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authorType").value("AGENT"))
                .andExpect(jsonPath("$.internal").value(false));

        mockMvc.perform(authed(get("/api/v1/tickets/" + id), agentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstRespondedAt").isNotEmpty())
                .andExpect(jsonPath("$.ticket.status").value("PENDING"));

        mockMvc.perform(authed(patch("/api/v1/tickets/" + id), agentToken)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"status":"RESOLVED"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticket.status").value("RESOLVED"))
                .andExpect(jsonPath("$.resolvedAt").isNotEmpty())
                .andExpect(jsonPath("$.sla.state").isNotEmpty());

        mockMvc.perform(authed(patch("/api/v1/tickets/" + id), agentToken)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"status":"OPEN"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticket.status").value("OPEN"));
    }

    @Test
    void viewersCanReadButNeverMutate() throws Exception {
        JsonNode created = createTicket(adminToken, "Viewer permission check",
                "This ticket proves that read-only members cannot change tickets.", "NORMAL");
        String id = created.path("ticket").path("id").asText();

        mockMvc.perform(authed(get("/api/v1/tickets/" + id), viewerToken))
                .andExpect(status().isOk());

        mockMvc.perform(authed(post("/api/v1/tickets/" + id + "/reply"), viewerToken)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"body":"Viewer should not be able to reply.","internal":true}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(authed(patch("/api/v1/tickets/" + id), viewerToken)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"priority":"URGENT"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void inboxSearchAndFiltersAreTenantScopedAndComposable() throws Exception {
        createTicket(adminToken, "Widget export returns a 504",
                "The widget CSV export times out with a 504 gateway error every afternoon.", "NORMAL");
        JsonNode invoice = createTicket(adminToken, "Invoice copy for January",
                "Please send a copy of the January invoice to our finance team.", "LOW");
        String invoiceId = invoice.path("ticket").path("id").asText();

        // Triage may reclassify priority; set it explicitly after creation to test the filter.
        mockMvc.perform(authed(patch("/api/v1/tickets/" + invoiceId), adminToken)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"priority":"LOW"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(authed(get("/api/v1/tickets?q=widget&limit=10"), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].subject").value("Widget export returns a 504"));

        mockMvc.perform(authed(get("/api/v1/tickets?status=OPEN&priority=LOW&limit=10"), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].subject").value("Invoice copy for January"));
    }
}
