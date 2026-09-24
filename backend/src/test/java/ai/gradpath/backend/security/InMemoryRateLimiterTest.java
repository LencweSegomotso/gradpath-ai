package ai.gradpath.backend.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

class InMemoryRateLimiterTest {

    @Test
    void tryConsume_allowsUpToThreshold_thenBlocks() {
        InMemoryRateLimiter limiter = new InMemoryRateLimiter(5, Duration.ofMinutes(15), Clock.systemUTC());

        for (int i = 0; i < 5; i++) {
            assertTrue(limiter.tryConsume("key"));
        }
        assertFalse(limiter.tryConsume("key"));
    }

    @Test
    void tryConsume_resetsAfterWindowElapses() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        InMemoryRateLimiter limiter = new InMemoryRateLimiter(1, Duration.ofMinutes(15), clock);

        assertTrue(limiter.tryConsume("key"));
        assertFalse(limiter.tryConsume("key"));

        clock.advance(Duration.ofMinutes(16));

        assertTrue(limiter.tryConsume("key"));
    }

    @Test
    void tryConsume_treatsDifferentKeysIndependently() {
        InMemoryRateLimiter limiter = new InMemoryRateLimiter(1, Duration.ofMinutes(15), Clock.systemUTC());

        assertTrue(limiter.tryConsume("key-a"));
        assertFalse(limiter.tryConsume("key-a"));
        assertTrue(limiter.tryConsume("key-b"));
    }

    @Test
    void tryConsume_isThreadSafe_underConcurrentAccess() throws InterruptedException, ExecutionException {
        InMemoryRateLimiter limiter = new InMemoryRateLimiter(5, Duration.ofMinutes(15), Clock.systemUTC());
        int threadCount = 20;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);

        List<Future<Boolean>> futures = new ArrayList<>();
        for (int i = 0; i < threadCount; i++) {
            futures.add(executor.submit(() -> {
                startLatch.await();
                return limiter.tryConsume("same-key");
            }));
        }
        startLatch.countDown();

        long allowedCount = 0;
        for (Future<Boolean> future : futures) {
            if (future.get()) {
                allowedCount++;
            }
        }
        executor.shutdown();

        assertEquals(5, allowedCount);
    }

    @Test
    void tryConsume_throwsIllegalArgumentException_whenKeyIsNull() {
        InMemoryRateLimiter limiter = new InMemoryRateLimiter(5, Duration.ofMinutes(15), Clock.systemUTC());

        assertThrows(IllegalArgumentException.class, () -> limiter.tryConsume(null));
    }

    @Test
    void tryConsume_throwsIllegalArgumentException_whenKeyIsEmpty() {
        InMemoryRateLimiter limiter = new InMemoryRateLimiter(5, Duration.ofMinutes(15), Clock.systemUTC());

        assertThrows(IllegalArgumentException.class, () -> limiter.tryConsume(""));
    }

    @Test
    void tryConsume_throwsIllegalArgumentException_whenKeyIsBlank() {
        InMemoryRateLimiter limiter = new InMemoryRateLimiter(5, Duration.ofMinutes(15), Clock.systemUTC());

        assertThrows(IllegalArgumentException.class, () -> limiter.tryConsume("   "));
    }

    @Test
    void constructor_throwsIllegalStateException_whenMaxAttemptsIsZeroOrNegative() {
        assertThrows(
            IllegalStateException.class,
            () -> new InMemoryRateLimiter(0, Duration.ofMinutes(15), Clock.systemUTC())
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenWindowIsZeroOrNegative() {
        assertThrows(
            IllegalStateException.class,
            () -> new InMemoryRateLimiter(5, Duration.ZERO, Clock.systemUTC())
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenClockIsNull() {
        assertThrows(
            IllegalStateException.class,
            () -> new InMemoryRateLimiter(5, Duration.ofMinutes(15), null)
        );
    }

    private static final class MutableClock extends Clock {
        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
