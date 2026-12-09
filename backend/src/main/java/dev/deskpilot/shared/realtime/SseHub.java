package dev.deskpilot.shared.realtime;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * Single-node SSE fan-out. Every event is also stored by RealtimeService, so replay and
 * reconnect remain correct if the process restarts. Redis pub/sub is the scale-out seam.
 */
@Component
public class SseHub {

    private static final Logger log = LoggerFactory.getLogger(SseHub.class);

    private final ConcurrentHashMap<UUID, Set<SseEmitter>> tenants = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<SseEmitter, UUID> emitterUsers = new ConcurrentHashMap<>();

    public SseHub(MeterRegistry meterRegistry) {
        Gauge.builder("deskpilot.sse.connections", this, SseHub::totalConnections)
                .description("Active SSE connections across all tenants")
                .register(meterRegistry);
    }

    public SseEmitter register(UUID tenantId, UUID userId) {
        SseEmitter emitter = new SseEmitter(0L);
        track(tenantId, userId, emitter);
        try {
            synchronized (emitter) {
                emitter.send(SseEmitter.event().name("connected").data("{\"online\":" + online(tenantId) + "}"));
            }
        } catch (Exception ex) {
            remove(tenantId, emitter);
        }
        return emitter;
    }

    void track(UUID tenantId, UUID userId, SseEmitter emitter) {
        Set<SseEmitter> emitters = tenants.computeIfAbsent(tenantId, key -> ConcurrentHashMap.newKeySet());
        emitters.add(emitter);
        emitterUsers.put(emitter, userId);
        emitter.onCompletion(() -> remove(tenantId, emitter));
        emitter.onTimeout(() -> remove(tenantId, emitter));
        emitter.onError(error -> remove(tenantId, emitter));
    }

    public boolean send(SseEmitter emitter, RealtimeEventView event) {
        try {
            synchronized (emitter) {
                emitter.send(SseEmitter.event()
                        .id(String.valueOf(event.id()))
                        .name(event.type())
                        .data(event.payload()));
            }
            return true;
        } catch (Exception ex) {
            // A dropped client must never fail the business transaction that produced the event.
            // Removing it is enough; completing an already-failed async context raises again.
            return false;
        }
    }

    /**
     * Marks the end of replay. Clients can then tell historical frames (replayed after a
     * reconnect or reload) from live frames and avoid re-notifying work the agent already saw.
     */
    public boolean sendReady(SseEmitter emitter) {
        try {
            synchronized (emitter) {
                emitter.send(SseEmitter.event().name("stream.ready").data("{}"));
            }
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    public void broadcast(UUID tenantId, RealtimeEventView event) {
        Set<SseEmitter> emitters = tenants.get(tenantId);
        if (emitters == null) {
            return;
        }
        for (SseEmitter emitter : emitters) {
            if (!send(emitter, event)) {
                remove(tenantId, emitter);
            }
        }
    }

    public int online(UUID tenantId) {
        Set<SseEmitter> emitters = tenants.get(tenantId);
        if (emitters == null) {
            return 0;
        }
        // Presence means people, not sockets: several tabs from the same agent count once.
        Set<Object> people = ConcurrentHashMap.newKeySet();
        for (SseEmitter emitter : emitters) {
            UUID userId = emitterUsers.get(emitter);
            people.add(userId != null ? userId : emitter);
        }
        return people.size();
    }

    private int totalConnections() {
        return tenants.values().stream().mapToInt(Set::size).sum();
    }

    private void remove(UUID tenantId, SseEmitter emitter) {
        Set<SseEmitter> emitters = tenants.get(tenantId);
        if (emitters != null) {
            emitters.remove(emitter);
        }
        emitterUsers.remove(emitter);
    }

    @Scheduled(fixedDelayString = "${deskpilot.sse.heartbeat-ms:20000}")
    public void heartbeat() {
        tenants.forEach((tenantId, emitters) -> {
            for (SseEmitter emitter : emitters) {
                try {
                    synchronized (emitter) {
                        emitter.send(SseEmitter.event().comment("keepalive"));
                    }
                } catch (Exception ex) {
                    remove(tenantId, emitter);
                }
            }
        });
    }
}
