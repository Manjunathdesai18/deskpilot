package dev.deskpilot.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "deskpilot.ai")
public record AiProperties(
        String provider,
        String model,
        String baseUrl,
        String apiKey,
        double confidenceThreshold,
        int timeoutSeconds,
        boolean inProcess) {
}
