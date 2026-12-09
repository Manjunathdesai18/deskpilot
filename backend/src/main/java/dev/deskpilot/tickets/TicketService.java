package dev.deskpilot.tickets;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.deskpilot.audit.AuditService;
import dev.deskpilot.shared.error.ApiException;
import dev.deskpilot.shared.outbox.OutboxService;
import dev.deskpilot.shared.realtime.RealtimeService;
import dev.deskpilot.shared.security.AuthUser;
import dev.deskpilot.shared.security.SecurityBeansConfig;
import dev.deskpilot.tickets.TicketDtos.AiView;
import dev.deskpilot.tickets.TicketDtos.CitationView;
import dev.deskpilot.tickets.TicketDtos.CommentView;
import dev.deskpilot.tickets.TicketDtos.CreateTicketRequest;
import dev.deskpilot.tickets.TicketDtos.InboundEmailRequest;
import dev.deskpilot.tickets.TicketDtos.InboundResult;
import dev.deskpilot.tickets.TicketDtos.ReplyRequest;
import dev.deskpilot.tickets.TicketDtos.SlaView;
import dev.deskpilot.tickets.TicketDtos.TicketDetail;
import dev.deskpilot.tickets.TicketDtos.TicketPage;
import dev.deskpilot.tickets.TicketDtos.TicketSummary;
import dev.deskpilot.tickets.TicketDtos.UpdateTicketRequest;
import dev.deskpilot.tickets.internal.Ticket;
import dev.deskpilot.tickets.internal.TicketComment;
import dev.deskpilot.tickets.internal.TicketCommentRepository;
import dev.deskpilot.tickets.internal.TicketRepository;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.persistence.criteria.Predicate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TicketService {

    private static final List<TicketStatus> ACTIVE_STATUSES = List.of(TicketStatus.OPEN, TicketStatus.PENDING);

    private final TicketRepository tickets;
    private final TicketCommentRepository comments;
    private final AuditService auditService;
    private final OutboxService outboxService;
    private final RealtimeService realtimeService;
    private final ApplicationEventPublisher events;
    private final ObjectMapper objectMapper;
    private final MeterRegistry meterRegistry;

    public TicketService(TicketRepository tickets, TicketCommentRepository comments,
                         AuditService auditService, OutboxService outboxService,
                         RealtimeService realtimeService, ApplicationEventPublisher events,
                         ObjectMapper objectMapper, MeterRegistry meterRegistry) {
        this.tickets = tickets;
        this.comments = comments;
        this.auditService = auditService;
        this.outboxService = outboxService;
        this.realtimeService = realtimeService;
        this.events = events;
        this.objectMapper = objectMapper;
        this.meterRegistry = meterRegistry;
    }

    @Transactional
    public TicketDetail create(UUID tenantId, AuthUser actor, CreateTicketRequest request,
                               TicketSource source, String messageId) {
        if (messageId != null) {
            Optional<Ticket> existing = tickets.findByTenantIdAndMessageId(tenantId, messageId);
            if (existing.isPresent()) {
                return get(tenantId, existing.get().getId());
            }
        }
        Instant now = Instant.now();
        Ticket ticket = new Ticket();
        ticket.setId(UUID.randomUUID());
        ticket.setTenantId(tenantId);
        ticket.setSubject(request.subject().trim());
        ticket.setDescription(request.description().trim());
        ticket.setStatus(TicketStatus.OPEN);
        ticket.setPriority(request.priority() == null ? TicketPriority.NORMAL : request.priority());
        ticket.setCategory(request.category() == null || request.category().isBlank()
                ? "uncategorized" : request.category().trim());
        ticket.setRequesterEmail(request.requesterEmail().trim().toLowerCase(Locale.ROOT));
        ticket.setRequesterName(request.requesterName().trim());
        ticket.setAssigneeId(request.assigneeId());
        ticket.setTags(normalizeTags(request.tags()));
        ticket.setSource(source);
        ticket.setMessageId(messageId);
        ticket.setTriageStatus(TriageStatus.PENDING);
        ticket.setCreatedAt(now);
        ticket.setUpdatedAt(now);
        tickets.save(ticket);

        auditService.record(tenantId, actor, "ticket.created", "ticket", ticket.getId().toString(),
                Map.of("subject", ticket.getSubject(), "source", source.name()));
        outboxService.append(tenantId, "ticket.created", ticket.getId(), Map.of(
                "ticketId", ticket.getId(),
                "subject", ticket.getSubject(),
                "requesterName", ticket.getRequesterName(),
                "requesterEmail", ticket.getRequesterEmail(),
                "priority", ticket.getPriority().name(),
                "source", source.name()));
        realtimeService.publish(tenantId, "ticket.created", ticket.getId(), Map.of(
                "ticketId", ticket.getId(),
                "subject", ticket.getSubject(),
                "requesterName", ticket.getRequesterName(),
                "status", ticket.getStatus().name(),
                "priority", ticket.getPriority().name()));
        events.publishEvent(new TicketCreatedEvent(tenantId, ticket.getId(), ticket.getSubject(),
                ticket.getDescription(), ticket.getRequesterEmail(), ticket.getRequesterName(),
                ticket.getPriority(), ticket.getCreatedAt()));
        meterRegistry.counter("deskpilot.tickets.created", "source", source.name()).increment();
        return toDetail(ticket, List.of());
    }

    @Transactional
    public InboundResult createInbound(UUID tenantId, InboundEmailRequest request, TicketSource source) {
        String messageId = request.messageId();
        if (messageId == null || messageId.isBlank()) {
            messageId = "auto-" + SecurityBeansConfig.sha256(tenantId + "|" + request.from().toLowerCase(Locale.ROOT)
                    + "|" + request.subject() + "|" + request.body());
        }
        Optional<Ticket> existing = tickets.findByTenantIdAndMessageId(tenantId, messageId);
        if (existing.isPresent()) {
            return new InboundResult(existing.get().getId(), true, toSummary(existing.get(), Instant.now()));
        }
        String requesterName = request.fromName() == null || request.fromName().isBlank()
                ? displayNameFromEmail(request.from()) : request.fromName().trim();
        TicketDetail created = create(tenantId, null, new CreateTicketRequest(
                request.subject(), request.body(), request.from(), requesterName,
                null, List.of(), null, null), source, messageId);
        return new InboundResult(created.ticket().id(), false, created.ticket());
    }

    @Transactional(readOnly = true)
    public TicketDetail get(UUID tenantId, UUID ticketId) {
        Ticket ticket = requireTicket(tenantId, ticketId);
        return toDetail(ticket, comments.findByTicketIdAndTenantIdOrderByCreatedAtAsc(ticketId, tenantId));
    }

    @Transactional(readOnly = true)
    public TicketPage list(UUID tenantId, TicketStatus status, TicketPriority priority, UUID assigneeId,
                           boolean unassigned, TriageStatus triageStatus, String category, String query,
                           Long cursor, int limit) {
        int capped = Math.max(1, Math.min(limit, 100));
        Specification<Ticket> base = filter(tenantId, status, priority, assigneeId, unassigned,
                triageStatus, category, query);
        Specification<Ticket> pageSpec = base.and((root, ignored, cb) ->
                cursor == null ? cb.conjunction() : cb.lessThan(root.get("seq"), cursor));
        List<Ticket> found = tickets.findAll(pageSpec,
                PageRequest.of(0, capped + 1, Sort.by(Sort.Direction.DESC, "seq"))).getContent();
        boolean more = found.size() > capped;
        List<Ticket> visible = more ? found.subList(0, capped) : found;
        Instant now = Instant.now();
        List<TicketSummary> items = visible.stream().map(ticket -> toSummary(ticket, now)).toList();
        String nextCursor = more && !visible.isEmpty()
                ? String.valueOf(visible.get(visible.size() - 1).getSeq()) : null;
        long total = tickets.count(base);
        return new TicketPage(items, nextCursor, total);
    }

    @Transactional
    public TicketDetail update(UUID tenantId, AuthUser actor, UUID ticketId, UpdateTicketRequest request) {
        Ticket ticket = requireTicket(tenantId, ticketId);
        Map<String, Object> diff = new LinkedHashMap<>();
        if (request.status() != null && request.status() != ticket.getStatus()) {
            diff.put("status", Map.of("from", ticket.getStatus().name(), "to", request.status().name()));
            applyStatus(ticket, request.status());
        }
        if (request.priority() != null && request.priority() != ticket.getPriority()) {
            diff.put("priority", Map.of("from", ticket.getPriority().name(), "to", request.priority().name()));
            ticket.setPriority(request.priority());
        }
        if (request.assigneeId() != null) {
            diff.put("assigneeId", Map.of("to", request.assigneeId().toString()));
            ticket.setAssigneeId(request.assigneeId());
        } else if (request.unassign() && ticket.getAssigneeId() != null) {
            diff.put("assigneeId", Map.of("from", ticket.getAssigneeId().toString(), "to", "unassigned"));
            ticket.setAssigneeId(null);
        }
        if (request.tags() != null) {
            String tags = normalizeTags(request.tags());
            if (!tags.equals(ticket.getTags())) {
                diff.put("tags", tags);
                ticket.setTags(tags);
            }
        }
        if (request.category() != null && !request.category().isBlank()
                && !request.category().equals(ticket.getCategory())) {
            diff.put("category", request.category().trim());
            ticket.setCategory(request.category().trim());
        }
        if (!diff.isEmpty()) {
            ticket.setUpdatedAt(Instant.now());
            tickets.save(ticket);
            auditService.record(tenantId, actor, "ticket.updated", "ticket", ticketId.toString(), diff);
            realtimeService.publish(tenantId, "ticket.updated", ticketId, Map.of(
                    "ticketId", ticketId,
                    "status", ticket.getStatus().name(),
                    "priority", ticket.getPriority().name(),
                    "assigneeId", ticket.getAssigneeId() == null ? "" : ticket.getAssigneeId().toString()));
            outboxService.append(tenantId, "ticket.updated", ticketId, Map.of(
                    "ticketId", ticketId,
                    "status", ticket.getStatus().name(),
                    "priority", ticket.getPriority().name()));
        }
        TicketDetail detail = toDetail(ticket, comments.findByTicketIdAndTenantIdOrderByCreatedAtAsc(ticketId, tenantId));
        return detail;
    }

    @Transactional
    public CommentView reply(UUID tenantId, AuthUser actor, UUID ticketId, ReplyRequest request) {
        Ticket ticket = requireTicket(tenantId, ticketId);
        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw ApiException.badRequest("Reopen the ticket before replying.");
        }
        Instant now = Instant.now();
        TicketComment comment = new TicketComment();
        comment.setId(UUID.randomUUID());
        comment.setTenantId(tenantId);
        comment.setTicketId(ticketId);
        comment.setAuthorType(AuthorType.AGENT);
        comment.setAuthorId(actor == null ? null : actor.userId());
        comment.setAuthorName(actor == null ? "DeskPilot" : actor.displayName());
        comment.setBody(request.body().trim());
        comment.setInternal(request.internal());
        comment.setCreatedAt(now);
        comments.save(comment);

        if (!request.internal() && ticket.getFirstRespondedAt() == null) {
            ticket.setFirstRespondedAt(now);
            if (ticket.getStatus() == TicketStatus.OPEN) {
                ticket.setStatus(TicketStatus.PENDING);
            }
        }
        ticket.setUpdatedAt(now);
        tickets.save(ticket);

        auditService.record(tenantId, actor, request.internal() ? "ticket.note_added" : "ticket.replied",
                "ticket", ticketId.toString(), Map.of("commentId", comment.getId().toString()));
        outboxService.append(tenantId, "ticket.replied", ticketId, Map.of(
                "ticketId", ticketId,
                "commentId", comment.getId(),
                "internal", request.internal(),
                "agentName", comment.getAuthorName()));
        realtimeService.publish(tenantId, "ticket.replied", ticketId, Map.of(
                "ticketId", ticketId,
                "commentId", comment.getId(),
                "authorName", comment.getAuthorName(),
                "authorType", comment.getAuthorType().name(),
                "body", comment.getBody(),
                "internal", comment.isInternal()));
        if (!request.internal()) {
            events.publishEvent(new TicketRepliedEvent(tenantId, ticketId, ticket.getSubject(),
                    ticket.getRequesterEmail(), ticket.getRequesterName(), comment.getBody(),
                    comment.getAuthorName(), false));
        }
        return toComment(comment);
    }

    @Transactional
    public void applySla(UUID tenantId, UUID ticketId, UUID policyId, Instant firstResponseDueAt,
                         Instant resolutionDueAt) {
        Ticket ticket = requireTicket(tenantId, ticketId);
        ticket.setSlaPolicyId(policyId);
        ticket.setFirstResponseDueAt(firstResponseDueAt);
        ticket.setResolutionDueAt(resolutionDueAt);
        ticket.setUpdatedAt(Instant.now());
        tickets.save(ticket);
        realtimeService.publish(tenantId, "ticket.sla_started", ticketId, Map.of(
                "ticketId", ticketId,
                "firstResponseDueAt", firstResponseDueAt,
                "resolutionDueAt", resolutionDueAt));
    }

    @Transactional
    public void applyTriage(UUID tenantId, UUID ticketId, TriageUpdate update) {
        Ticket ticket = requireTicket(tenantId, ticketId);
        ticket.setCategory(update.category());
        ticket.setPriority(update.priority());
        ticket.setSentiment(update.sentiment());
        ticket.setAiConfidence(update.confidence());
        ticket.setAiSummary(update.summary());
        ticket.setAiSuggestedReply(update.suggestedReply());
        ticket.setAiCitations(writeCitations(update.citations()));
        ticket.setTriageStatus(update.status());
        ticket.setUpdatedAt(Instant.now());
        tickets.save(ticket);

        comments.deleteByTicketIdAndTenantIdAndAuthorType(ticketId, tenantId, AuthorType.AI);
        TicketComment note = new TicketComment();
        note.setId(UUID.randomUUID());
        note.setTenantId(tenantId);
        note.setTicketId(ticketId);
        note.setAuthorType(AuthorType.AI);
        note.setAuthorName("DeskPilot AI");
        note.setBody(aiNote(update));
        note.setInternal(true);
        note.setCitations(writeCitations(update.citations()));
        note.setCreatedAt(Instant.now());
        comments.save(note);

        auditService.record(tenantId, null, "ticket.triaged", "ticket", ticketId.toString(), Map.of(
                "category", update.category(),
                "priority", update.priority().name(),
                "confidence", update.confidence(),
                "triageStatus", update.status().name()));
        outboxService.append(tenantId, "ticket.triaged", ticketId, Map.of(
                "ticketId", ticketId,
                "category", update.category(),
                "priority", update.priority().name(),
                "confidence", update.confidence(),
                "triageStatus", update.status().name()));
        realtimeService.publish(tenantId, "ticket.triaged", ticketId, Map.of(
                "ticketId", ticketId,
                "category", update.category(),
                "priority", update.priority().name(),
                "confidence", update.confidence(),
                "triageStatus", update.status().name(),
                "needsReview", update.status() == TriageStatus.NEEDS_REVIEW));
        meterRegistry.counter("deskpilot.ai.triage.completed").increment();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markTriageFailed(UUID tenantId, UUID ticketId, String reason) {
        Ticket ticket = requireTicket(tenantId, ticketId);
        ticket.setTriageStatus(TriageStatus.FAILED);
        ticket.setUpdatedAt(Instant.now());
        tickets.save(ticket);
        realtimeService.publish(tenantId, "ticket.triage_failed", ticketId, Map.of(
                "ticketId", ticketId,
                "reason", reason == null ? "unknown" : reason));
    }

    @Transactional
    public boolean markBreach(UUID tenantId, UUID ticketId, String breachType, Instant now) {
        Ticket ticket = requireTicket(tenantId, ticketId);
        boolean changed = false;
        if ("FIRST_RESPONSE".equals(breachType)
                && !ticket.isFirstResponseBreached()
                && ticket.getFirstRespondedAt() == null
                && ticket.getFirstResponseDueAt() != null
                && !ticket.getFirstResponseDueAt().isAfter(now)
                && ACTIVE_STATUSES.contains(ticket.getStatus())) {
            ticket.setFirstResponseBreached(true);
            changed = true;
        }
        if ("RESOLUTION".equals(breachType)
                && !ticket.isResolutionBreached()
                && ticket.getResolvedAt() == null
                && ticket.getResolutionDueAt() != null
                && !ticket.getResolutionDueAt().isAfter(now)
                && ACTIVE_STATUSES.contains(ticket.getStatus())) {
            ticket.setResolutionBreached(true);
            changed = true;
        }
        if (!changed) {
            return false;
        }
        ticket.setUpdatedAt(now);
        tickets.save(ticket);
        Instant dueAt = "FIRST_RESPONSE".equals(breachType)
                ? ticket.getFirstResponseDueAt() : ticket.getResolutionDueAt();
        auditService.record(tenantId, null, "sla.breached", "ticket", ticketId.toString(),
                Map.of("breachType", breachType, "dueAt", String.valueOf(dueAt)));
        outboxService.append(tenantId, "sla.breached", ticketId, Map.of(
                "ticketId", ticketId,
                "breachType", breachType,
                "priority", ticket.getPriority().name(),
                "dueAt", dueAt));
        realtimeService.publish(tenantId, "sla.breached", ticketId, Map.of(
                "ticketId", ticketId,
                "breachType", breachType,
                "priority", ticket.getPriority().name(),
                "subject", ticket.getSubject()));
        meterRegistry.counter("deskpilot.sla.breaches", "type", breachType).increment();
        return true;
    }

    @Transactional(readOnly = true)
    public Optional<SystemTicket> findSystemTicket(UUID tenantId, UUID ticketId) {
        return tickets.findByIdAndTenantId(ticketId, tenantId).map(this::toSystem);
    }

    @Transactional(readOnly = true)
    public Optional<SystemTicket> findSystemTicketByPublicId(UUID ticketId) {
        return tickets.findByPublicId(ticketId).map(this::toSystem);
    }

    @Transactional(readOnly = true)
    public List<SystemTicket> findActiveSlaTickets() {
        return tickets.findActiveForSla(ACTIVE_STATUSES).stream().map(this::toSystem).toList();
    }

    @Transactional(readOnly = true)
    public List<SystemTicket> findDueFirstResponses(Instant now, int limit) {
        return tickets.findDueFirstResponses(now, ACTIVE_STATUSES, PageRequest.of(0, Math.min(limit, 500)))
                .stream().map(this::toSystem).toList();
    }

    @Transactional(readOnly = true)
    public List<SystemTicket> findDueResolutions(Instant now, int limit) {
        return tickets.findDueResolutions(now, ACTIVE_STATUSES, PageRequest.of(0, Math.min(limit, 500)))
                .stream().map(this::toSystem).toList();
    }

    @Transactional(readOnly = true)
    public List<TicketAnalyticsRow> analyticsRows(UUID tenantId) {
        return tickets.findByTenantId(tenantId).stream()
                .map(ticket -> new TicketAnalyticsRow(ticket.getId(), ticket.getStatus(), ticket.getPriority(),
                        ticket.getCategory(), ticket.getAssigneeId(), ticket.getCreatedAt(), ticket.getFirstRespondedAt(),
                        ticket.getResolvedAt(), ticket.getFirstResponseDueAt(), ticket.getResolutionDueAt(),
                        ticket.isFirstResponseBreached(), ticket.isResolutionBreached(),
                        ticket.getTriageStatus(), ticket.getAiConfidence()))
                .toList();
    }

    private Specification<Ticket> filter(UUID tenantId, TicketStatus status, TicketPriority priority,
                                         UUID assigneeId, boolean unassigned, TriageStatus triageStatus,
                                         String category, String query) {
        return (root, ignored, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), tenantId));
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (priority != null) {
                predicates.add(cb.equal(root.get("priority"), priority));
            }
            if (unassigned) {
                predicates.add(cb.isNull(root.get("assigneeId")));
            } else if (assigneeId != null) {
                predicates.add(cb.equal(root.get("assigneeId"), assigneeId));
            }
            if (triageStatus != null) {
                predicates.add(cb.equal(root.get("triageStatus"), triageStatus));
            }
            if (category != null && !category.isBlank()) {
                predicates.add(cb.equal(root.get("category"), category.trim()));
            }
            if (query != null && !query.isBlank()) {
                String like = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("subject")), like),
                        cb.like(cb.lower(root.get("requesterName")), like),
                        cb.like(cb.lower(root.get("requesterEmail")), like),
                        cb.like(cb.lower(root.get("description")), like)));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private void applyStatus(Ticket ticket, TicketStatus target) {
        ticket.setStatus(target);
        Instant now = Instant.now();
        if (target == TicketStatus.RESOLVED) {
            if (ticket.getResolvedAt() == null) {
                ticket.setResolvedAt(now);
            }
            ticket.setClosedAt(null);
        } else if (target == TicketStatus.CLOSED) {
            ticket.setClosedAt(now);
            if (ticket.getResolvedAt() == null) {
                ticket.setResolvedAt(now);
            }
        } else {
            ticket.setResolvedAt(null);
            ticket.setClosedAt(null);
        }
    }

    private Ticket requireTicket(UUID tenantId, UUID ticketId) {
        return tickets.findByIdAndTenantId(ticketId, tenantId)
                .orElseThrow(() -> ApiException.notFound("Ticket not found"));
    }

    private TicketSummary toSummary(Ticket ticket, Instant now) {
        return new TicketSummary(ticket.getId(), ticket.getSubject(), ticket.getRequesterName(),
                ticket.getRequesterEmail(), ticket.getStatus(), ticket.getPriority(), ticket.getCategory(),
                ticket.getSentiment(), ticket.getAssigneeId(), splitTags(ticket.getTags()), ticket.getSource(),
                ticket.getTriageStatus(), ticket.getAiConfidence(), ticket.isFirstResponseBreached(),
                ticket.isResolutionBreached(), slaState(ticket, now), ticket.getFirstResponseDueAt(),
                ticket.getResolutionDueAt(), ticket.getCreatedAt(), ticket.getUpdatedAt());
    }

    private TicketDetail toDetail(Ticket ticket, List<TicketComment> commentList) {
        return new TicketDetail(toSummary(ticket, Instant.now()), ticket.getDescription(), ticket.getMessageId(),
                new SlaView(ticket.getFirstResponseDueAt(), ticket.getResolutionDueAt(),
                        ticket.getFirstRespondedAt(), ticket.getResolvedAt(), ticket.isFirstResponseBreached(),
                        ticket.isResolutionBreached(), slaState(ticket, Instant.now())),
                new AiView(ticket.getTriageStatus(), ticket.getAiConfidence(), ticket.getAiSummary(),
                        ticket.getAiSuggestedReply(), parseCitations(ticket.getAiCitations())),
                commentList.stream().map(this::toComment).toList(),
                ticket.getFirstRespondedAt(), ticket.getResolvedAt(), ticket.getClosedAt());
    }

    private CommentView toComment(TicketComment comment) {
        return new CommentView(comment.getId(), comment.getAuthorType(), comment.getAuthorName(),
                comment.getBody(), comment.isInternal(), parseCitations(comment.getCitations()),
                comment.getCreatedAt());
    }

    private SystemTicket toSystem(Ticket ticket) {
        return new SystemTicket(ticket.getId(), ticket.getTenantId(), ticket.getSubject(), ticket.getDescription(),
                ticket.getRequesterName(), ticket.getRequesterEmail(), ticket.getPriority(), ticket.getStatus(),
                ticket.getCategory(), ticket.getSentiment(), ticket.getTags(), ticket.getCreatedAt(),
                ticket.getSlaPolicyId(), ticket.getFirstResponseDueAt(), ticket.getResolutionDueAt(),
                ticket.getFirstRespondedAt(), ticket.getResolvedAt(), ticket.isFirstResponseBreached(),
                ticket.isResolutionBreached(), ticket.getTriageStatus(), ticket.getAiConfidence(),
                ticket.getAiSummary(), ticket.getAiSuggestedReply(), ticket.getAiCitations());
    }

    private String slaState(Ticket ticket, Instant now) {
        if (ticket.getStatus() == TicketStatus.RESOLVED || ticket.getStatus() == TicketStatus.CLOSED) {
            return ticket.isFirstResponseBreached() || ticket.isResolutionBreached() ? "BREACHED" : "MET";
        }
        if (ticket.isFirstResponseBreached() || ticket.isResolutionBreached()) {
            return "BREACHED";
        }
        Instant next = null;
        if (ticket.getFirstRespondedAt() == null) {
            next = ticket.getFirstResponseDueAt();
        }
        if (ticket.getResolvedAt() == null && ticket.getResolutionDueAt() != null
                && (next == null || ticket.getResolutionDueAt().isBefore(next))) {
            next = ticket.getResolutionDueAt();
        }
        if (next == null) {
            return "ON_TRACK";
        }
        if (next.isBefore(now)) {
            return "BREACHED";
        }
        if (next.isBefore(now.plusSeconds(3600))) {
            return "AT_RISK";
        }
        return "ON_TRACK";
    }

    private List<CitationView> parseCitations(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<CitationView>>() {
            });
        } catch (Exception ex) {
            return List.of();
        }
    }

    private String writeCitations(List<CitationRef> citations) {
        if (citations == null || citations.isEmpty()) {
            return "[]";
        }
        try {
            return objectMapper.writeValueAsString(citations);
        } catch (Exception ex) {
            return "[]";
        }
    }

    private String aiNote(TriageUpdate update) {
        StringBuilder body = new StringBuilder("AI triage complete · ")
                .append(update.category()).append(" · ").append(update.priority().name()).append('\n')
                .append(update.summary());
        if (update.suggestedReply() != null && !update.suggestedReply().isBlank()) {
            body.append("\n\nSuggested reply:\n").append(update.suggestedReply());
        }
        if (update.citations() != null && !update.citations().isEmpty()) {
            body.append("\n\nSources:");
            update.citations().forEach(citation -> body.append("\n• ").append(citation.title()));
        }
        return body.toString();
    }

    private String normalizeTags(List<String> tags) {
        if (tags == null) {
            return "";
        }
        return tags.stream().filter(tag -> tag != null && !tag.isBlank())
                .map(tag -> tag.trim().toLowerCase(Locale.ROOT))
                .map(tag -> tag.length() > 40 ? tag.substring(0, 40) : tag)
                .distinct().limit(8).collect(java.util.stream.Collectors.joining(","));
    }

    private List<String> splitTags(String tags) {
        if (tags == null || tags.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(tags.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    private String displayNameFromEmail(String email) {
        String local = email.split("@")[0].replace('.', ' ').replace('_', ' ').replace('-', ' ');
        if (local.isBlank()) {
            return "Customer";
        }
        return Character.toUpperCase(local.charAt(0)) + local.substring(1);
    }
}
