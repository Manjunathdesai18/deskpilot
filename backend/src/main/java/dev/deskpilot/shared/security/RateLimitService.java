package dev.deskpilot.shared.security;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import dev.deskpilot.shared.error.ApiException;
import org.springframework.stereotype.Service;

/**
 * Small in-process fixed-window limiter. Redis-backed limiting is the next step when the API
 * runs as more than one instance; the filter/controller call sites do not change.
 */
@Service
public class RateLimitService {

    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final AtomicLong requests = new AtomicLong();

    public void check(String bucket, int limit, long windowSeconds) {
        long now = Instant.now().getEpochSecond();
        windows.compute(bucket, (key, existing) -> {
            if (existing == null || now - existing.start >= windowSeconds) {
                return new Window(now, 1);
            }
            if (existing.count >= limit) {
                throw ApiException.tooManyRequests("Too many requests. Try again shortly.");
            }
            return new Window(existing.start, existing.count + 1);
        });
        if (requests.incrementAndGet() % 10_000 == 0) {
            windows.entrySet().removeIf(entry -> now - entry.getValue().start > 3600);
        }
    }

    /** Test hook: reset all windows so api tests never trip the production limiter. */
    public void reset() {
        windows.clear();
    }

    private record Window(long start, int count) {
    }
}
