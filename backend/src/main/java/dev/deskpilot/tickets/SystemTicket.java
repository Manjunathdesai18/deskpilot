package dev.deskpilot.tickets;

import java.time.Instant;
import java.util.UUID;

/**
 * Read model used by the SLA and AI modules so they never reach into ticket persistence.
 */
public record SystemTicket(
        UUID id,
        UUID tenantId,
        String subject,
        String description,
        String requesterName,
        String requesterEmail,
        TicketPriority priority,
        TicketStatus status,
        String category,
        String sentiment,
        String tags,
        Instant createdAt,
        UUID slaPolicyId,
        Instant firstResponseDueAt,
        Instant resolutionDueAt,
        Instant firstRespondedAt,
        Instant resolvedAt,
        boolean firstResponseBreached,
        boolean resolutionBreached,
        TriageStatus triageStatus,
        Double aiConfidence,
        String aiSummary,
        String aiSuggestedReply,
        String aiCitations) {
}
