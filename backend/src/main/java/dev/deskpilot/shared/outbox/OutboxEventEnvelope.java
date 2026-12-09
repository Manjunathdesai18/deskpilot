package dev.deskpilot.shared.outbox;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;

public record OutboxEventEnvelope(
        UUID id,
        String type,
        UUID tenantId,
        UUID aggregateId,
        Instant occurredAt,
        JsonNode data) {
}
