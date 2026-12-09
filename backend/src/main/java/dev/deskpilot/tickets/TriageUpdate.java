package dev.deskpilot.tickets;

import java.util.List;
import java.util.UUID;

public record TriageUpdate(
        String category,
        TicketPriority priority,
        String sentiment,
        double confidence,
        String summary,
        String suggestedReply,
        List<CitationRef> citations,
        TriageStatus status) {
}
