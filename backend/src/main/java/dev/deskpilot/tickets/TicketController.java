package dev.deskpilot.tickets;

import java.util.UUID;

import dev.deskpilot.shared.security.AuthUser;
import dev.deskpilot.tickets.TicketDtos.CreateTicketRequest;
import dev.deskpilot.tickets.TicketDtos.ReplyRequest;
import dev.deskpilot.tickets.TicketDtos.TicketDetail;
import dev.deskpilot.tickets.TicketDtos.TicketPage;
import dev.deskpilot.tickets.TicketDtos.UpdateTicketRequest;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tickets")
@Tag(name = "Tickets")
@SecurityRequirement(name = "bearerAuth")
public class TicketController {

    private final TicketService ticketService;

    public TicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','AGENT')")
    public TicketDetail create(@AuthenticationPrincipal AuthUser user,
                               @Valid @RequestBody CreateTicketRequest request) {
        TicketDetail created = ticketService.create(user.tenantId(), user, request, TicketSource.MANUAL, null);
        return ticketService.get(user.tenantId(), created.ticket().id());
    }

    @GetMapping
    public TicketPage list(@AuthenticationPrincipal AuthUser user,
                           @RequestParam(required = false) TicketStatus status,
                           @RequestParam(required = false) TicketPriority priority,
                           @RequestParam(required = false) UUID assigneeId,
                           @RequestParam(defaultValue = "false") boolean unassigned,
                           @RequestParam(required = false) TriageStatus triageStatus,
                           @RequestParam(required = false) String category,
                           @RequestParam(required = false) String q,
                           @RequestParam(required = false) Long cursor,
                           @RequestParam(defaultValue = "30") int limit) {
        return ticketService.list(user.tenantId(), status, priority, assigneeId, unassigned,
                triageStatus, category, q, cursor, limit);
    }

    @GetMapping("/{id}")
    public TicketDetail get(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return ticketService.get(user.tenantId(), id);
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','AGENT')")
    public TicketDetail update(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id,
                               @Valid @RequestBody UpdateTicketRequest request) {
        return ticketService.update(user.tenantId(), user, id, request);
    }

    @PostMapping("/{id}/reply")
    @PreAuthorize("hasAnyRole('ADMIN','AGENT')")
    public TicketDtos.CommentView reply(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id,
                                        @Valid @RequestBody ReplyRequest request) {
        return ticketService.reply(user.tenantId(), user, id, request);
    }
}
