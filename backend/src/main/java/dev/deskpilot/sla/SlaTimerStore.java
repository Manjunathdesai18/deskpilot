package dev.deskpilot.sla;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import dev.deskpilot.tickets.SystemTicket;
import dev.deskpilot.tickets.TicketService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Redis ZSETs hold due timestamps so the breach worker does not table-scan every ticket.
 * The store is rebuilt from Postgres on startup, so losing Redis only delays detection.
 * When Redis is disabled (local/test) the scheduler falls back to indexed database queries.
 */
@Component
public class SlaTimerStore {

    private static final Logger log = LoggerFactory.getLogger(SlaTimerStore.class);
    private static final String FIRST_KEY = "deskpilot:sla:first-response";
    private static final String RESOLUTION_KEY = "deskpilot:sla:resolution";

    private final StringRedisTemplate redis;
    private final TicketService ticketService;
    private final boolean enabled;

    public SlaTimerStore(StringRedisTemplate redis, TicketService ticketService,
                         @Value("${deskpilot.sla.redis-enabled:false}") boolean enabled) {
        this.redis = redis;
        this.ticketService = ticketService;
        this.enabled = enabled;
    }

    public boolean enabled() {
        return enabled;
    }

    public void add(SystemTicket ticket) {
        if (!enabled) {
            return;
        }
        try {
            if (ticket.firstResponseDueAt() != null && ticket.firstRespondedAt() == null) {
                redis.opsForZSet().add(FIRST_KEY, ticket.id().toString(),
                        ticket.firstResponseDueAt().toEpochMilli());
            }
            if (ticket.resolutionDueAt() != null && ticket.resolvedAt() == null) {
                redis.opsForZSet().add(RESOLUTION_KEY, ticket.id().toString(),
                        ticket.resolutionDueAt().toEpochMilli());
            }
        } catch (Exception ex) {
            log.warn("Could not add SLA timer for {}: {}", ticket.id(), ex.getMessage());
        }
    }

    /**
     * @return due ticket IDs, or null if Redis is unreachable so the caller can fall back to SQL.
     */
    public List<UUID> popDue(String kind, Instant now, int limit) {
        if (!enabled) {
            return null;
        }
        String key = "FIRST_RESPONSE".equals(kind) ? FIRST_KEY : RESOLUTION_KEY;
        try {
            Set<String> members = redis.opsForZSet().rangeByScore(key, 0, now.toEpochMilli(), 0, limit);
            if (members == null || members.isEmpty()) {
                return List.of();
            }
            redis.opsForZSet().remove(key, members.toArray());
            List<UUID> ids = new ArrayList<>();
            for (String member : members) {
                try {
                    ids.add(UUID.fromString(member));
                } catch (IllegalArgumentException ignored) {
                    // A stale/corrupt member must not stop the batch.
                }
            }
            return ids;
        } catch (Exception ex) {
            log.warn("Redis SLA timer read failed; falling back to database scan: {}", ex.getMessage());
            return null;
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(fixedDelayString = "${deskpilot.sla.rebuild-ms:300000}", initialDelay = 30000)
    public void rebuild() {
        if (!enabled) {
            return;
        }
        List<SystemTicket> active = ticketService.findActiveSlaTickets();
        try {
            redis.delete(FIRST_KEY);
            redis.delete(RESOLUTION_KEY);
            for (SystemTicket ticket : active) {
                add(ticket);
            }
            log.info("Rebuilt SLA timers for {} active tickets", active.size());
        } catch (Exception ex) {
            log.warn("Could not rebuild SLA timers: {}", ex.getMessage());
        }
    }
}
