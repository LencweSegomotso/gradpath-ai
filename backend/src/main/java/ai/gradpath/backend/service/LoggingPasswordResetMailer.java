package ai.gradpath.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Development/test-only default {@link PasswordResetMailer}: no SMTP/SES
 * provider is configured for this project yet, so this implementation only
 * logs that a reset email would have been sent — it never actually sends
 * one. It deliberately never logs the recipient address or the raw token
 * either.
 *
 * <p>{@code @Profile({"dev", "test"})} is an explicit allow-list, not a
 * {@code "!prod"} deny-list: this bean registers only under those two named
 * profiles. {@code application.yml} — shared by every environment —
 * deliberately sets no default active profile, so any environment that
 * forgets to activate one (including a future production deployment) gets
 * no {@link PasswordResetMailer} bean and {@link AuthService} fails to
 * start, rather than silently shipping a deployment that never actually
 * delivers password-reset emails. {@code dev} is activated explicitly, not
 * by a shared default: {@code pom.xml}'s {@code spring-boot-maven-plugin}
 * configuration activates it for local {@code ./mvnw spring-boot:run}
 * launches, and {@code infra/docker-compose.yml}'s
 * {@code SPRING_PROFILES_ACTIVE} activates it for the development Compose
 * environment. {@code test} is activated by
 * {@code src/test/resources/application.yml} for the backend test suite.
 */
@Component
@Profile({"dev", "test"})
public class LoggingPasswordResetMailer implements PasswordResetMailer {

    private static final Logger log = LoggerFactory.getLogger(LoggingPasswordResetMailer.class);

    @Override
    public void sendPasswordResetEmail(String email, String rawToken) {
        log.info("Password reset email requested; no email provider is configured, so no email was sent.");
    }
}
