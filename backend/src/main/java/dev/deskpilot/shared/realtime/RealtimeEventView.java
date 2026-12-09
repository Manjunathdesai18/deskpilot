package dev.deskpilot.shared.realtime;

import java.time.Instant;
import java.util.UUID;

public record RealtimeEventView(Long id, String type, UUID ticketId, String payload, Instant createdAt) {
}
