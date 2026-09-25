package ai.gradpath.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Development/test-only default {@link PasswordResetMailer}: this
 * implementation only logs that a reset email would have been sent — it
 * never actually sends one. A real SMTP implementation,
 * {@link SmtpPasswordResetMailer}, exists behind the "smtp" profile, but no
 * environment currently activates it, so no environment sends real email
 * yet. This class deliberately never logs the recipient address or the raw
 * token either.
 *
 * <p>{@code @Profile({"dev & !smtp", "test & !smtp"})} is an explicit
 * allow-list, not a {@code "!prod"} deny-list: this bean registers only
 * under "dev" or "test", and only when "smtp" is NOT also active. The
 * {@code & !smtp} clause is what makes this mutually exclusive with
 * {@link SmtpPasswordResetMailer} (whose own {@code @Profile("smtp")} has
 * no such carve-out) — without it, activating e.g. {@code "dev,smtp"}
 * together (a plausible way to test the real mailer without editing
 * {@code application.yml}) would register both beans and fail
 * {@link AuthService}'s single-{@link PasswordResetMailer} constructor
 * injection with {@code NoUniqueBeanDefinitionException}. With it, "smtp"
 * always wins whenever it is active, regardless of what else is active
 * alongside it. {@code application.yml} — shared by every environment —
 * deliberately sets no default active profile, so any environment that
 * activates none of "dev"/"test"/"smtp" gets no {@link PasswordResetMailer}
 * bean and {@link AuthService} fails to start, rather than silently
 * shipping a deployment that never actually delivers password-reset
 * emails. {@code dev} is activated explicitly, not by a shared default:
 * {@code pom.xml}'s {@code spring-boot-maven-plugin} configuration
 * activates it for local {@code ./mvnw spring-boot:run} launches, and
 * {@code infra/docker-compose.yml}'s {@code SPRING_PROFILES_ACTIVE}
 * activates it for the development Compose environment. {@code test} is
 * activated by {@code src/test/resources/application.yml} for the backend
 * test suite.
 */
@Component
@Profile({"dev & !smtp", "test & !smtp"})
public class LoggingPasswordResetMailer implements PasswordResetMailer {

    private static final Logger log = LoggerFactory.getLogger(LoggingPasswordResetMailer.class);

    @Override
    public void sendPasswordResetEmail(String email, String rawToken) {
        log.info("Password reset email requested; no email provider is configured, so no email was sent.");
    }
}
