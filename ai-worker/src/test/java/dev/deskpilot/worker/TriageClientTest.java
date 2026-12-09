package dev.deskpilot.worker;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class TriageClientTest {

    private final WorkerProperties properties = new WorkerProperties(
            "http://api.test:8080", "secret-token", "ticket-events", "group", 1, 5);

    @Test
    void postsTheTenantAndTicketToTheInternalEndpointWithTheToken() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://api.test:8080");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TriageClient client = new TriageClient(properties, builder);

        server.expect(requestTo("http://api.test:8080/api/v1/internal/tenants/t1/tickets/abc/triage?force=false"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(header("X-Internal-Token", "secret-token"))
                .andRespond(withSuccess());

        client.triage("t1", "abc", false);
        server.verify();
    }

    @Test
    void clientErrorsAreNotRetried() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://api.test:8080");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TriageClient client = new TriageClient(properties, builder);

        server.expect(requestTo("http://api.test:8080/api/v1/internal/tenants/t1/tickets/missing/triage?force=false"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"not_found\"}"));

        assertThatCode(() -> client.triage("t1", "missing", false)).doesNotThrowAnyException();
        server.verify();
    }
}
