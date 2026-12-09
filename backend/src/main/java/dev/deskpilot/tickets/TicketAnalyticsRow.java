package dev.deskpilot.tickets;

import java.time.Instant;
import java.util.UUID;

public record TicketAnalyticsRow(
        UUID id,
        TicketStatus status,
        TicketPriority priority,
        String category,
        UUID assigneeId,
        Instant createdAt,
        Instant firstRespondedAt,
        Instant resolvedAt,
        Instant firstResponseDueAt,
        Instant resolutionDueAt,
        boolean firstResponseBreached,
        boolean resolutionBreached,
        TriageStatus triageStatus,
        Double aiConfidence) {
}
