package dev.deskpilot.worker;

import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class TicketEventConsumerTest {

    @Mock
    private TriageClient triageClient;

    private TicketEventConsumer consumer;

    @BeforeEach
    void setUp() {
        consumer = new TicketEventConsumer(triageClient, new EventDeduplicator(), new ObjectMapper(),
                new SimpleMeterRegistry());
    }

    @Test
    void triagesCreatedTicketsAndDropsDuplicateDeliveries() {
        String eventId = UUID.randomUUID().toString();
        String tenantId = UUID.randomUUID().toString();
        String ticketId = UUID.randomUUID().toString();
        String payload = """
                {"id":"%s","type":"ticket.created","tenantId":"%s","aggregateId":"%s","data":{"ticketId":"%s"}}
                """.formatted(eventId, tenantId, ticketId, ticketId);

        consumer.onEvent(record(payload));
        consumer.onEvent(record(payload));

        verify(triageClient, times(1)).triage(tenantId, ticketId, false);
    }

    @Test
    void ignoresEventsThatAreNotTicketCreated() {
        String payload = """
                {"id":"5f2b01aa-0ea1-44f7-a1be-903f7e191317","type":"ticket.replied",
                 "tenantId":"5f2b01aa-0ea1-44f7-a1be-903f7e191318","aggregateId":"5f2b01aa-0ea1-44f7-a1be-903f7e191319"}
                """;

        consumer.onEvent(record(payload));

        verify(triageClient, times(0)).triage(anyString(), anyString(), anyBoolean());
    }

    @Test
    void malformedEventsAreSkippedWithoutThrowing() {
        consumer.onEvent(record("{not-json"));

        verify(triageClient, times(0)).triage(anyString(), anyString(), anyBoolean());
    }

    private ConsumerRecord<String, String> record(String value) {
        return new ConsumerRecord<>("ticket-events", 0, 0L, "key", value);
    }
}
