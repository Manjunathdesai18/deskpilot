package dev.deskpilot.tickets.internal;

import java.time.Instant;
import java.util.UUID;

import dev.deskpilot.tickets.TicketPriority;
import dev.deskpilot.tickets.TicketSource;
import dev.deskpilot.tickets.TicketStatus;
import dev.deskpilot.tickets.TriageStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "tickets")
@Getter
@Setter
@NoArgsConstructor
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long seq;

    @Column(nullable = false, unique = true)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false)
    private String subject;

    @Column(nullable = false)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TicketStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TicketPriority priority;

    @Column(nullable = false)
    private String category;

    private String sentiment;

    @Column(name = "requester_email", nullable = false)
    private String requesterEmail;

    @Column(name = "requester_name", nullable = false)
    private String requesterName;

    @Column(name = "assignee_id")
    private UUID assigneeId;

    @Column(nullable = false)
    private String tags = "";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TicketSource source;

    @Column(name = "message_id")
    private String messageId;

    @Column(name = "sla_policy_id")
    private UUID slaPolicyId;

    @Column(name = "first_response_due_at")
    private Instant firstResponseDueAt;

    @Column(name = "resolution_due_at")
    private Instant resolutionDueAt;

    @Column(name = "first_responded_at")
    private Instant firstRespondedAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "first_response_breached", nullable = false)
    private boolean firstResponseBreached;

    @Column(name = "resolution_breached", nullable = false)
    private boolean resolutionBreached;

    @Enumerated(EnumType.STRING)
    @Column(name = "triage_status", nullable = false)
    private TriageStatus triageStatus = TriageStatus.PENDING;

    @Column(name = "ai_confidence")
    private Double aiConfidence;

    @Column(name = "ai_summary")
    private String aiSummary;

    @Column(name = "ai_suggested_reply")
    private String aiSuggestedReply;

    @Column(name = "ai_citations")
    private String aiCitations;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;
}
