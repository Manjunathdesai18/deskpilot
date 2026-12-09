package dev.deskpilot.worker;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "worker")
public record WorkerProperties(
        String apiBaseUrl,
        String internalToken,
        String topic,
        String groupId,
        int concurrency,
        int timeoutSeconds) {
}
