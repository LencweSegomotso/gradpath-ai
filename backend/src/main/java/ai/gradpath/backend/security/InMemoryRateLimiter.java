package ai.gradpath.backend.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

public class InMemoryRateLimiter implements RateLimiter {

    private final int maxAttempts;
    private final Duration window;
    private final Clock clock;
    private final ConcurrentHashMap<String, AtomicReference<Window>> windows = new ConcurrentHashMap<>();

    public InMemoryRateLimiter(int maxAttempts, Duration window, Clock clock) {
        if (maxAttempts <= 0) {
            throw new IllegalStateException("maxAttempts must be positive");
        }
        if (window == null || window.isZero() || window.isNegative()) {
            throw new IllegalStateException("window must be positive");
        }
        if (clock == null) {
            throw new IllegalStateException("clock must not be null");
        }
        this.maxAttempts = maxAttempts;
        this.window = window;
        this.clock = clock;
    }

    @Override
    public boolean tryConsume(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("key must not be null or blank");
        }

        Instant now = clock.instant();
        AtomicReference<Window> ref = windows.computeIfAbsent(key, k -> new AtomicReference<>(new Window(now, 0)));

        while (true) {
            Window current = ref.get();
            Window next;
            if (now.isAfter(current.startedAt().plus(window))) {
                next = new Window(now, 1);
            } else if (current.count() >= maxAttempts) {
                return false;
            } else {
                next = new Window(current.startedAt(), current.count() + 1);
            }
            if (ref.compareAndSet(current, next)) {
                return true;
            }
        }
    }

    private record Window(Instant startedAt, int count) {
    }
}
