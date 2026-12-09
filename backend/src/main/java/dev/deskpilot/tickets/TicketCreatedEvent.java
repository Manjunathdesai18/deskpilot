package dev.deskpilot.tickets;

import java.time.Instant;
import java.util.UUID;

public record TicketCreatedEvent(
        UUID tenantId,
        UUID ticketId,
        String subject,
        String description,
        String requesterEmail,
        String requesterName,
        TicketPriority priority,
        Instant createdAt) {
}
