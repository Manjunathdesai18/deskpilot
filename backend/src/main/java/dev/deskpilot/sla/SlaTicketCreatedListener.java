package dev.deskpilot.sla;

import dev.deskpilot.tickets.TicketCreatedEvent;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Starts the SLA clock for a new ticket. Kept separate from {@link SlaService} so the
 * after-commit callback enters a fresh transaction: writes made from an after-commit
 * callback otherwise reuse the completed persistence context and are discarded.
 */
@Component
public class SlaTicketCreatedListener {

    private final SlaService slaService;

    public SlaTicketCreatedListener(SlaService slaService) {
        this.slaService = slaService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Order(0)
    public void onTicketCreated(TicketCreatedEvent event) {
        slaService.startForNewTicket(event.tenantId(), event.ticketId(), event.priority(), event.createdAt());
    }
}
