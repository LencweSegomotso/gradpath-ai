package ai.gradpath.backend.service;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

/**
 * Proves {@link LoggingPasswordResetMailer}'s {@code @Profile("!prod")} is
 * effective: it must be absent when the {@code prod} profile is active, so
 * that a production deployment without a real {@link PasswordResetMailer}
 * bean fails to start ({@code AuthService} requires one) rather than
 * silently running with a mailer that never sends anything.
 */
class LoggingPasswordResetMailerProfileTest {

    @Test
    void isRegistered_whenProdProfileIsNotActive() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().setActiveProfiles("dev");
            context.register(LoggingPasswordResetMailer.class);
            context.refresh();

            assertNotNull(context.getBean(PasswordResetMailer.class));
        }
    }

    @Test
    void isNotRegistered_whenProdProfileIsActive() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().setActiveProfiles("prod");
            context.register(LoggingPasswordResetMailer.class);
            context.refresh();

            assertThrows(NoSuchBeanDefinitionException.class, () -> context.getBean(PasswordResetMailer.class));
        }
    }
}
