package dev.deskpilot.worker;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

/**
 * Bounded, thread-safe memory of processed event IDs. Kafka delivery is at-least-once,
 * so duplicates are expected after rebalances. The API triage call is also idempotent
 * (force=false), giving two layers of protection without a shared cache dependency.
 */
@Component
public class EventDeduplicator {

    private static final int MAX_ENTRIES = 10_000;

    private final Set<String> seen = Collections.newSetFromMap(Collections.synchronizedMap(
            new LinkedHashMap<>(256, 0.75f, false) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                    return size() > MAX_ENTRIES;
                }
            }));

    /** @return true the first time this event ID is observed. */
    public boolean firstSeen(String eventId) {
        if (eventId == null || eventId.isBlank()) {
            return true;
        }
        synchronized (seen) {
            return seen.add(eventId);
        }
    }
}
