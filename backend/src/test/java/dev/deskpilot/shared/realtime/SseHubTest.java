package dev.deskpilot.shared.realtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.io.IOException;
import java.time.Instant;
import java.util.UUID;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class SseHubTest {

    private final SseHub hub = new SseHub(new SimpleMeterRegistry());

    @Test
    void broadcastDropsFailedClientWithoutThrowing() {
        UUID tenantId = UUID.randomUUID();
        SseEmitter broken = new SseEmitter(0L) {
            @Override
            public void send(SseEventBuilder builder) throws IOException {
                throw new IOException("client disconnected");
            }

            @Override
            public void complete() {
                throw new IllegalStateException("async context already failed");
            }
        };
        hub.track(tenantId, UUID.randomUUID(), broken);
        RealtimeEventView event = new RealtimeEventView(1L, "ticket.created", UUID.randomUUID(), "{}", Instant.now());

        assertThatCode(() -> hub.broadcast(tenantId, event)).doesNotThrowAnyException();
        assertThat(hub.online(tenantId)).isZero();
    }

    @Test
    void onlineCountsUniqueUsersPerTenant() {
        UUID tenant = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        UUID maya = UUID.randomUUID();
        UUID leo = UUID.randomUUID();
        hub.track(tenant, maya, new SseEmitter(0L));
        hub.track(tenant, maya, new SseEmitter(0L));
        hub.track(tenant, leo, new SseEmitter(0L));
        hub.track(other, leo, new SseEmitter(0L));

        assertThat(hub.online(tenant)).isEqualTo(2);
        assertThat(hub.online(other)).isEqualTo(1);
    }
}
