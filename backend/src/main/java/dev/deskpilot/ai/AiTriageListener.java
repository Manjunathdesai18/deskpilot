package dev.deskpilot.ai;

import dev.deskpilot.tickets.TicketCreatedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * In-process path for local/dev. In the Docker profile AI_IN_PROCESS=false and the
 * outbox-fed ai-worker calls the internal triage endpoint instead.
 */
@Component
public class AiTriageListener {

    private static final Logger log = LoggerFactory.getLogger(AiTriageListener.class);

    private final TriageService triageService;
    private final AiProperties properties;

    public AiTriageListener(TriageService triageService, AiProperties properties) {
        this.triageService = triageService;
        this.properties = properties;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Order(10)
    public void onTicketCreated(TicketCreatedEvent event) {
        log.debug("Ticket created event received for {} (inProcess={})", event.ticketId(), properties.inProcess());
        if (!properties.inProcess()) {
            return;
        }
        try {
            triageService.triage(event.tenantId(), event.ticketId(), false);
        } catch (Exception ex) {
            log.error("In-process triage failed for ticket {}", event.ticketId(), ex);
        }
    }
}
