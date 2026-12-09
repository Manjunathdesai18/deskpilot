package dev.deskpilot.worker;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Calls the API's internal triage endpoint. The endpoint is token-protected and
 * tenant-addressed; the worker never talks to the database directly.
 */
@Component
public class TriageClient {

    private static final Logger log = LoggerFactory.getLogger(TriageClient.class);

    private final RestClient restClient;
    private final WorkerProperties properties;

    @Autowired
    public TriageClient(WorkerProperties properties) {
        this(properties, RestClient.builder()
                .baseUrl(trimTrailingSlash(properties.apiBaseUrl()))
                .requestFactory(requestFactory(properties)));
    }

    TriageClient(WorkerProperties properties, RestClient.Builder builder) {
        this.properties = properties;
        this.restClient = builder.build();
    }

    private static SimpleClientHttpRequestFactory requestFactory(WorkerProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        int timeout = Math.max(2, properties.timeoutSeconds());
        factory.setConnectTimeout((int) Duration.ofSeconds(Math.min(10, timeout)).toMillis());
        factory.setReadTimeout((int) Duration.ofSeconds(timeout).toMillis());
        return factory;
    }

    public void triage(String tenantId, String ticketId, boolean force) {
        try {
            restClient.post()
                    .uri("/api/v1/internal/tenants/{tenantId}/tickets/{ticketId}/triage?force={force}",
                            tenantId, ticketId, force)
                    .header("X-Internal-Token", properties.internalToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .toBodilessEntity();
            log.debug("Triaged ticket {} for tenant {}", ticketId, tenantId);
        } catch (RestClientResponseException ex) {
            // 4xx responses are permanent: retrying cannot fix a missing ticket or a bad token.
            if (ex.getStatusCode().is4xxClientError()) {
                log.warn("Triage rejected for ticket {} ({}): {}", ticketId, ex.getStatusCode(),
                        ex.getResponseBodyAsString());
                return;
            }
            throw ex;
        }
    }

    private static String trimTrailingSlash(String value) {
        if (value == null || value.isBlank()) {
            return "http://localhost:8080";
        }
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
