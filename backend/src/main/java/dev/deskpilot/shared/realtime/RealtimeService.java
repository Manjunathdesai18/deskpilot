package dev.deskpilot.shared.realtime;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persists every real-time event before broadcasting it. Reconnecting clients replay from
 * Last-Event-ID, so a dropped SSE connection does not lose inbox updates.
 */
@Service
public class RealtimeService {

    private final RealtimeEventRepository repository;
    private final SseHub sseHub;
    private final ObjectMapper objectMapper;

    public RealtimeService(RealtimeEventRepository repository, SseHub sseHub, ObjectMapper objectMapper) {
        this.repository = repository;
        this.sseHub = sseHub;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void publish(UUID tenantId, String type, UUID ticketId, Object payload) {
        String json;
        try {
            json = objectMapper.writeValueAsString(payload == null ? java.util.Map.of() : payload);
        } catch (JsonProcessingException ex) {
            json = "{}";
        }
        RealtimeEvent event = new RealtimeEvent();
        event.setTenantId(tenantId);
        event.setEventType(type);
        event.setTicketId(ticketId);
        event.setPayload(json);
        event.setCreatedAt(Instant.now());
        RealtimeEvent saved = repository.save(event);
        sseHub.broadcast(tenantId, new RealtimeEventView(saved.getSeq(), type, ticketId, json, saved.getCreatedAt()));
    }

    @Transactional(readOnly = true)
    public List<RealtimeEventView> replay(UUID tenantId, long afterSeq, int limit) {
        int capped = Math.max(1, Math.min(limit, 500));
        return repository.findByTenantIdAndSeqGreaterThanOrderBySeqAsc(tenantId, afterSeq, PageRequest.of(0, capped))
                .stream()
                .map(event -> new RealtimeEventView(event.getSeq(), event.getEventType(), event.getTicketId(),
                        event.getPayload(), event.getCreatedAt()))
                .toList();
    }
}
