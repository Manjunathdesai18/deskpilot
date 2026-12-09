package dev.deskpilot.shared.outbox;

import java.util.List;
import java.util.concurrent.TimeUnit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * At-least-once relay. Consumers deduplicate on the envelope id. Failures leave the row
 * unpublished so the next poll retries it instead of losing the event.
 */
@Component
@ConditionalOnProperty(name = "deskpilot.kafka.enabled", havingValue = "true")
public class KafkaOutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(KafkaOutboxRelay.class);

    private final OutboxEventRepository repository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final String topic;

    public KafkaOutboxRelay(OutboxEventRepository repository,
                            KafkaTemplate<String, String> kafkaTemplate,
                            ObjectMapper objectMapper,
                            @Value("${deskpilot.kafka.topic-ticket-events:ticket-events}") String topic) {
        this.repository = repository;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.topic = topic;
    }

    @Scheduled(fixedDelayString = "${deskpilot.kafka.poll-interval-ms:3000}")
    public void relay() {
        List<OutboxEvent> batch = repository.findTop100ByPublishedAtIsNullOrderByCreatedAtAsc();
        for (OutboxEvent event : batch) {
            try {
                JsonNode data = objectMapper.readTree(event.getPayload());
                OutboxEventEnvelope envelope = new OutboxEventEnvelope(
                        event.getId(), event.getEventType(), event.getTenantId(),
                        event.getAggregateId(), event.getCreatedAt(), data);
                String json = objectMapper.writeValueAsString(envelope);
                kafkaTemplate.send(topic, event.getTenantId().toString(), json)
                        .get(10, TimeUnit.SECONDS);
                event.setPublishedAt(java.time.Instant.now());
                repository.save(event);
            } catch (Exception ex) {
                event.setAttempts(event.getAttempts() + 1);
                repository.save(event);
                log.warn("Outbox event {} could not be published (attempt {}): {}",
                        event.getId(), event.getAttempts(), ex.getMessage());
            }
        }
    }
}
