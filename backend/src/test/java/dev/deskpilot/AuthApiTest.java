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

class AuthApiTest extends ApiTestSupport {

    @Test
    void meReturnsTheAuthenticatedUserAndTenant() throws Exception {
        mockMvc.perform(authed(get("/api/v1/auth/me"), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.email").value("admin@acme.test"))
                .andExpect(jsonPath("$.user.role").value("ADMIN"))
                .andExpect(jsonPath("$.tenant.slug").value("acme-test"));
    }

    @Test
    void loginRejectsAnIncorrectPassword() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"email":"admin@acme.test","password":"wrong-password","tenantSlug":"acme-test"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("invalid_credentials"));
    }

    @Test
    void unauthenticatedRequestsAreRejected() throws Exception {
        mockMvc.perform(get("/api/v1/tickets"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("unauthorized"));
    }

    @Test
    void refreshTokenRotationDetectsReuseAndRevokesTheFamily() throws Exception {
        JsonNode session = json(mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"email":"agent@acme.test","password":"Demo123!","tenantSlug":"acme-test"}
                                """))
                .andExpect(status().isOk())
                .andReturn());
        String original = session.path("refreshToken").asText();
        assertThat(original).isNotBlank();

        JsonNode rotated = json(mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshBody(original))))
                .andExpect(status().isOk())
                .andReturn());
        String replacement = rotated.path("refreshToken").asText();
        assertThat(replacement).isNotBlank().isNotEqualTo(original);

        // Reusing the consumed token is treated as theft and revokes every token in the family.
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshBody(original))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshBody(replacement))))
                .andExpect(status().isUnauthorized());
    }

    private record RefreshBody(String refreshToken) {
    }
}
