package dev.deskpilot;

import com.fasterxml.jackson.databind.JsonNode;
import dev.deskpilot.support.ApiTestSupport;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AnalyticsAndAuditApiTest extends ApiTestSupport {

    @Test
    void summaryReflectsLiveTicketActivity() throws Exception {
        JsonNode created = createTicket(adminToken, "Refund not received",
                "The customer was charged twice and the refund has not arrived after five business days.",
                "HIGH");
        String id = created.path("ticket").path("id").asText();

        mockMvc.perform(authed(post("/api/v1/tickets/" + id + "/reply"), adminToken)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"body":"We have refunded the duplicate charge; it should appear in 3-5 days.","internal":false}
                                """))
                .andExpect(status().isOk());

        JsonNode summary = json(mockMvc.perform(authed(get("/api/v1/analytics/summary?days=14"), adminToken))
                .andExpect(status().isOk())
                .andReturn());

        assertThat(summary.path("totalTickets").asLong()).isEqualTo(1);
        assertThat(summary.path("activeTickets").asLong()).isEqualTo(1);
        assertThat(summary.path("unassignedTickets").asLong()).isEqualTo(1);
        assertThat(summary.path("aiTriaged").asLong() + summary.path("needsReview").asLong()).isEqualTo(1);
        assertThat(summary.path("volumeByDay")).isNotEmpty();
        assertThat(summary.path("volumeByCategory")).isNotEmpty();
        assertThat(summary.path("statusBreakdown")).isNotEmpty();
        assertThat(summary.path("priorityBreakdown")).isNotEmpty();

        mockMvc.perform(authed(get("/api/v1/analytics/summary?days=0"), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTickets").value(1));
    }

    @Test
    void auditTrailIsAppendOnlyAndAdminOnly() throws Exception {
        createTicket(adminToken, "Audit trail probe",
                "Creating this ticket must write an audit entry.", "NORMAL");

        JsonNode entries = json(mockMvc.perform(authed(get("/api/v1/audit?limit=50"), adminToken))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(entries).isNotEmpty();

        boolean hasCreated = false;
        boolean hasTriaged = false;
        for (JsonNode entry : entries) {
            String action = entry.path("action").asText();
            if ("ticket.created".equals(action)) {
                hasCreated = true;
            }
            if ("ticket.triaged".equals(action)) {
                hasTriaged = true;
            }
            assertThat(entry.path("actor").asText()).isNotBlank();
        }
        assertThat(hasCreated).isTrue();
        assertThat(hasTriaged).isTrue();

        mockMvc.perform(authed(get("/api/v1/audit"), agentToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(authed(get("/api/v1/audit"), adminBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void slaPoliciesExposeTheTenantTargets() throws Exception {
        mockMvc.perform(authed(get("/api/v1/sla/policies"), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].firstResponseMinutes").value(60))
                .andExpect(jsonPath("$[0].resolutionMinutes").value(480));
    }
}
