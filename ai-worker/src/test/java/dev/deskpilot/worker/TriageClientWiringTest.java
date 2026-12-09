package dev.deskpilot.worker;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guards the production wiring: Spring must be able to construct TriageClient
 * from its single public constructor. The MockRestServiceServer tests use the
 * package-private test constructor, so they cannot catch a missing @Autowired.
 */
class TriageClientWiringTest {

    @Test
    void springConstructsTheClientFromItsPublicConstructor() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.registerBean(WorkerProperties.class, () -> new WorkerProperties(
                    "http://api.test:8080", "secret-token", "ticket-events", "group", 1, 5));
            context.register(TriageClient.class);
            context.refresh();

            assertThat(context.getBean(TriageClient.class)).isNotNull();
        }
    }
}
