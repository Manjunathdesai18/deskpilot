package dev.deskpilot.tickets;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import dev.deskpilot.tickets.TicketDtos.CitationView;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class TicketDtos {

    private TicketDtos() {
    }

    public record CreateTicketRequest(
            @NotBlank @Size(max = 300) String subject,
            @NotBlank @Size(max = 50_000) String description,
            @NotBlank @Email String requesterEmail,
            @NotBlank @Size(max = 120) String requesterName,
            TicketPriority priority,
            List<String> tags,
            UUID assigneeId,
            String category) {
    }

    public record UpdateTicketRequest(
            TicketStatus status,
            TicketPriority priority,
            UUID assigneeId,
            boolean unassign,
            List<String> tags,
            String category) {
    }

    public record ReplyRequest(
            @NotBlank @Size(max = 20_000) String body,
            boolean internal) {
    }

    public record CitationView(UUID articleId, String title) {
    }

    public record CommentView(
            UUID id,
            AuthorType authorType,
            String authorName,
            String body,
            boolean internal,
            List<CitationView> citations,
            Instant createdAt) {
    }

    public record SlaView(
            Instant firstResponseDueAt,
            Instant resolutionDueAt,
            Instant firstRespondedAt,
            Instant resolvedAt,
            boolean firstResponseBreached,
            boolean resolutionBreached,
            String state) {
    }

    public record AiView(
            TriageStatus triageStatus,
            Double confidence,
            String summary,
            String suggestedReply,
            List<CitationView> citations) {
    }

    public record TicketSummary(
            UUID id,
            String subject,
            String requesterName,
            String requesterEmail,
            TicketStatus status,
            TicketPriority priority,
            String category,
            String sentiment,
            UUID assigneeId,
            List<String> tags,
            TicketSource source,
            TriageStatus triageStatus,
            Double aiConfidence,
            boolean firstResponseBreached,
            boolean resolutionBreached,
            String slaState,
            Instant firstResponseDueAt,
            Instant resolutionDueAt,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record TicketDetail(
            TicketSummary ticket,
            String description,
            String messageId,
            SlaView sla,
            AiView ai,
            List<CommentView> comments,
            Instant firstRespondedAt,
            Instant resolvedAt,
            Instant closedAt) {
    }

    public record TicketPage(List<TicketSummary> items, String nextCursor, long total) {
    }

    public record StreamPresence(int online) {
    }

    public record InboundEmailRequest(
            @NotBlank @Email String from,
            String fromName,
            @NotBlank @Size(max = 300) String subject,
            @NotBlank @Size(max = 50_000) String body,
            String messageId) {
    }

    public record InboundWebhookRequest(
            @NotBlank String tenantSlug,
            @NotBlank @Email String from,
            String fromName,
            @NotBlank @Size(max = 300) String subject,
            @NotBlank @Size(max = 50_000) String body,
            String messageId) {
    }

    public record InboundResult(UUID ticketId, boolean duplicate, TicketSummary ticket) {
    }
}
