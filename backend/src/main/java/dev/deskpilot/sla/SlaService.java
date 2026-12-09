package dev.deskpilot.sla;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import dev.deskpilot.sla.internal.SlaPolicy;
import dev.deskpilot.sla.internal.SlaPolicyRepository;
import dev.deskpilot.tickets.SystemTicket;
import dev.deskpilot.tickets.TicketPriority;
import dev.deskpilot.tickets.TicketService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SlaService {

    private static final Logger log = LoggerFactory.getLogger(SlaService.class);

    private final SlaPolicyRepository policies;
    private final TicketService ticketService;
    private final SlaTimerStore timerStore;

    public SlaService(SlaPolicyRepository policies, TicketService ticketService, SlaTimerStore timerStore) {
        this.policies = policies;
        this.ticketService = ticketService;
        this.timerStore = timerStore;
    }

    /**
     * Applies the SLA policy inside the ticket-creation transaction. Joining the caller
     * (instead of starting REQUIRES_NEW after commit) avoids holding two pooled
     * connections per request and keeps the ticket and its deadlines atomic.
     */
    @Transactional(propagation = Propagation.REQUIRED)
    public void startForNewTicket(UUID tenantId, UUID ticketId, TicketPriority priority, Instant createdAt) {
        applyPolicy(tenantId, ticketId, priority, createdAt);
    }

    public void recalculate(UUID tenantId, UUID ticketId) {
        ticketService.findSystemTicket(tenantId, ticketId).ifPresent(ticket -> {
            if (ticket.firstRespondedAt() == null) {
                applyPolicy(tenantId, ticketId, ticket.priority(), ticket.createdAt());
            } else {
                applyPolicy(tenantId, ticketId, ticket.priority(), ticket.createdAt());
            }
        });
    }

    public List<PolicyView> listPolicies(UUID tenantId) {
        return policies.findByTenantIdOrderByPriorityAsc(tenantId).stream()
                .map(policy -> new PolicyView(policy.getId(), policy.getName(), policy.getPriority(),
                        policy.getFirstResponseMinutes(), policy.getResolutionMinutes(), policy.getTimezone(),
                        policy.getWorkdayStart(), policy.getWorkdayEnd(), policy.getWorkdays()))
                .toList();
    }

    private void applyPolicy(UUID tenantId, UUID ticketId, TicketPriority priority, Instant createdAt) {
        SlaPolicy policy = policies.findByTenantIdAndPriority(tenantId, priority)
                .or(() -> policies.findByTenantIdOrderByPriorityAsc(tenantId).stream().findFirst())
                .orElse(null);
        if (policy == null) {
            log.debug("No SLA policy configured for tenant {}", tenantId);
            return;
        }
        Instant firstResponseDue = BusinessHours.addBusinessMinutes(createdAt,
                policy.getFirstResponseMinutes(), policy);
        Instant resolutionDue = BusinessHours.addBusinessMinutes(createdAt,
                policy.getResolutionMinutes(), policy);
        ticketService.applySla(tenantId, ticketId, policy.getId(), firstResponseDue, resolutionDue);
        ticketService.findSystemTicket(tenantId, ticketId).ifPresent(timerStore::add);
    }

    public record PolicyView(UUID id, String name, TicketPriority priority, int firstResponseMinutes,
                             int resolutionMinutes, String timezone, int workdayStart, int workdayEnd,
                             String workdays) {
    }
}
