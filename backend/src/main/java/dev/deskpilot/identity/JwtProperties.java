package dev.deskpilot.identity;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "deskpilot.jwt")
public record JwtProperties(String secret, long accessTtlMinutes, long refreshTtlDays) {
}
