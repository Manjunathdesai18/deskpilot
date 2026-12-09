package dev.deskpilot.worker;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumes the transactional-outbox envelope produced by the API and drives triage.
 * Only {@code ticket.created} is actionable today; other events are acknowledged so
 * they do not clog the consumer group.
 */
@Component
public class TicketEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(TicketEventConsumer.class);

    private final TriageClient triageClient;
    private final EventDeduplicator deduplicator;
    private final ObjectMapper objectMapper;
    private final MeterRegistry meterRegistry;

    public TicketEventConsumer(TriageClient triageClient, EventDeduplicator deduplicator,
                               ObjectMapper objectMapper, MeterRegistry meterRegistry) {
        this.triageClient = triageClient;
        this.deduplicator = deduplicator;
        this.objectMapper = objectMapper;
        this.meterRegistry = meterRegistry;
    }

    @KafkaListener(
            topics = "${worker.topic:ticket-events}",
            groupId = "${worker.group-id:deskpilot-ai-worker}",
            concurrency = "${worker.concurrency:2}")
    public void onEvent(ConsumerRecord<String, String> record) {
        JsonNode envelope;
        try {
            envelope = objectMapper.readTree(record.value());
        } catch (Exception ex) {
            log.warn("Skipping malformed Kafka record at {}-{}:{}", record.topic(), record.partition(),
                    record.offset(), ex);
            return;
        }

        String type = envelope.path("type").asText("");
        if (!"ticket.created".equals(type)) {
            log.trace("Ignoring {} event at offset {}", type, record.offset());
            return;
        }

        String eventId = envelope.path("id").asText(null);
        String tenantId = envelope.path("tenantId").asText(null);
        String ticketId = envelope.path("aggregateId").asText(null);
        if (tenantId == null || ticketId == null) {
            log.warn("ticket.created envelope is missing tenantId/aggregateId: {}", record.value());
            return;
        }
        if (!deduplicator.firstSeen(eventId)) {
            log.debug("Duplicate event {} for ticket {}; skipping", eventId, ticketId);
            return;
        }

        // Throwing here hands the record back to the Kafka error handler for retry.
        triageClient.triage(tenantId, ticketId, false);
        meterRegistry.counter("deskpilot.worker.events", "type", type, "outcome", "triaged").increment();
        log.info("Processed ticket.created for ticket {} (event {})", ticketId, eventId);
    }
}
