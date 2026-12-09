package dev.deskpilot.tickets;

import java.util.UUID;

public record TicketRepliedEvent(
        UUID tenantId,
        UUID ticketId,
        String subject,
        String requesterEmail,
        String requesterName,
        String body,
        String agentName,
        boolean internal) {
}
