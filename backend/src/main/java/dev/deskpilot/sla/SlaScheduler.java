package dev.deskpilot.sla;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import dev.deskpilot.tickets.SystemTicket;
import dev.deskpilot.tickets.TicketService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class SlaScheduler {

    private static final Logger log = LoggerFactory.getLogger(SlaScheduler.class);

    private final TicketService ticketService;
    private final SlaTimerStore timerStore;

    public SlaScheduler(TicketService ticketService, SlaTimerStore timerStore) {
        this.ticketService = ticketService;
        this.timerStore = timerStore;
    }

    @Scheduled(fixedDelayString = "${deskpilot.sla.poll-interval-ms:15000}",
            initialDelayString = "${deskpilot.sla.initial-delay-ms:5000}")
    public void scan() {
        Instant now = Instant.now();
        boolean redisMode = timerStore.enabled();
        if (redisMode) {
            List<UUID> first = timerStore.popDue("FIRST_RESPONSE", now, 200);
            List<UUID> resolution = timerStore.popDue("RESOLUTION", now, 200);
            if (first != null && resolution != null) {
                processIds(first, "FIRST_RESPONSE", now);
                processIds(resolution, "RESOLUTION", now);
                return;
            }
            log.debug("SLA timer store unavailable, using database fallback");
        }
        scanDatabase(now);
    }

    private void processIds(List<UUID> ids, String type, Instant now) {
        for (UUID id : ids) {
            ticketService.findSystemTicketByPublicId(id).ifPresent(ticket ->
                    ticketService.markBreach(ticket.tenantId(), id, type, now));
        }
    }

    private void scanDatabase(Instant now) {
        List<SystemTicket> dueFirst = ticketService.findDueFirstResponses(now, 200);
        for (SystemTicket ticket : dueFirst) {
            ticketService.markBreach(ticket.tenantId(), ticket.id(), "FIRST_RESPONSE", now);
        }
        List<SystemTicket> dueResolution = ticketService.findDueResolutions(now, 200);
        for (SystemTicket ticket : dueResolution) {
            ticketService.markBreach(ticket.tenantId(), ticket.id(), "RESOLUTION", now);
        }
        if (!dueFirst.isEmpty() || !dueResolution.isEmpty()) {
            log.info("SLA scan marked {} first-response and {} resolution breaches",
                    dueFirst.size(), dueResolution.size());
        }
    }
}
