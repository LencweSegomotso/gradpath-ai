package ai.gradpath.backend.config;

import ai.gradpath.backend.security.InMemoryRateLimiter;
import ai.gradpath.backend.security.RateLimiter;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Rate limiter for the login and registration endpoints (CLAUDE.md security
 * rule 11). A single shared limiter instance is used for both; {@link
 * ai.gradpath.backend.service.AuthService} namespaces its keys per endpoint
 * and client IP (e.g. {@code "register:127.0.0.1"}), so the two endpoints
 * never share attempt counts with each other or across clients.
 */
@Configuration
public class RateLimiterConfig {

    @Bean
    public RateLimiter authRateLimiter(
        Clock clock,
        @Value("${app.rate-limit.auth.max-attempts:5}") int maxAttempts,
        @Value("${app.rate-limit.auth.window-minutes:15}") long windowMinutes
    ) {
        return new InMemoryRateLimiter(maxAttempts, Duration.ofMinutes(windowMinutes), clock);
    }
}
