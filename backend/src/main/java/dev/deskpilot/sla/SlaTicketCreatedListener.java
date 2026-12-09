package dev.deskpilot.sla;

import dev.deskpilot.tickets.TicketCreatedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Starts the SLA clock for a new ticket in the same transaction that creates it.
 *
 * <p>This deliberately runs before commit rather than as an after-commit callback.
 * An after-commit listener that starts a {@code REQUIRES_NEW} transaction needs a
 * second pooled connection while the request still holds its first one. With ten
 * concurrent requests and a ten-connection Hikari pool, every connection is held by
 * a committed transaction waiting for a second connection — a pool deadlock that
 * only surfaces under load. Joining the original transaction keeps ticket and SLA
 * writes atomic and needs one connection per request.
 */
@Component
public class SlaTicketCreatedListener {

    private final SlaService slaService;

    public SlaTicketCreatedListener(SlaService slaService) {
        this.slaService = slaService;
    }

    @EventListener
    @Order(0)
    public void onTicketCreated(TicketCreatedEvent event) {
        slaService.startForNewTicket(event.tenantId(), event.ticketId(), event.priority(), event.createdAt());
    }
}
