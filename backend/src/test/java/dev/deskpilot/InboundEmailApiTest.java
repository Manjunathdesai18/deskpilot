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

class InboundEmailApiTest extends ApiTestSupport {

    @Test
    void webhookCreatesATicketAndDeduplicatesByMessageId() throws Exception {
        String payload = """
                {"tenantSlug":"acme-test","from":"customer@example.com","fromName":"Casey Customer",
                 "subject":"Password reset email missing","body":"I cannot sign in and the password reset email never arrives.",
                 "messageId":"inbound-message-1"}
                """;

        JsonNode first = json(mockMvc.perform(post("/api/v1/inbound/email")
                        .header("X-Inbound-Secret", INBOUND_SECRET_A)
                        .contentType(APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicate").value(false))
                .andReturn());
        String ticketId = first.path("ticketId").asText();
        assertThat(ticketId).isNotBlank();

        mockMvc.perform(post("/api/v1/inbound/email")
                        .header("X-Inbound-Secret", INBOUND_SECRET_A)
                        .contentType(APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicate").value(true))
                .andExpect(jsonPath("$.ticketId").value(ticketId));

        assertThat(ticketCount(tenantA)).isEqualTo(1);

        mockMvc.perform(authed(get("/api/v1/tickets/" + ticketId), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticket.source").value("WEBHOOK"))
                .andExpect(jsonPath("$.messageId").value("inbound-message-1"))
                .andExpect(jsonPath("$.ticket.requesterEmail").value("customer@example.com"));
    }

    @Test
    void webhookRejectsAnInvalidSecret() throws Exception {
        mockMvc.perform(post("/api/v1/inbound/email")
                        .header("X-Inbound-Secret", "not-the-secret")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"tenantSlug":"acme-test","from":"customer@example.com",
                                 "subject":"Rejected","body":"This should never create a ticket.","messageId":"bad-1"}
                                """))
                .andExpect(status().isUnauthorized());

        assertThat(ticketCount(tenantA)).isZero();
    }

    @Test
    void generatedMessageIdsAreStableForIdenticalEmails() throws Exception {
        String payload = """
                {"tenantSlug":"acme-test","from":"repeat@example.com",
                 "subject":"Duplicate without an id","body":"The same email delivered twice."}
                """;

        JsonNode first = json(mockMvc.perform(post("/api/v1/inbound/email")
                        .header("X-Inbound-Secret", INBOUND_SECRET_A)
                        .contentType(APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andReturn());

        mockMvc.perform(post("/api/v1/inbound/email")
                        .header("X-Inbound-Secret", INBOUND_SECRET_A)
                        .contentType(APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicate").value(true))
                .andExpect(jsonPath("$.ticketId").value(first.path("ticketId").asText()));

        assertThat(ticketCount(tenantA)).isEqualTo(1);
    }
}
