package ai.gradpath.backend.service;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

/**
 * Proves {@link LoggingPasswordResetMailer}'s
 * {@code @Profile({"dev & !smtp", "test & !smtp"})} is effective in
 * isolation: registered under plain "dev"/"test", absent under any other
 * profile (e.g. a future "prod"). See
 * {@link PasswordResetMailerProfileExclusivityTest} for coverage of the
 * "smtp" carve-out itself — the scenario where "dev"/"test" and "smtp" are
 * active together.
 */
class LoggingPasswordResetMailerProfileTest {

    @Test
    void isRegistered_whenDevProfileIsActiveAlone() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().setActiveProfiles("dev");
            context.register(LoggingPasswordResetMailer.class);
            context.refresh();

            assertNotNull(context.getBean(PasswordResetMailer.class));
        }
    }

    @Test
    void isNotRegistered_whenNeitherDevNorTestIsActive() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().setActiveProfiles("prod");
            context.register(LoggingPasswordResetMailer.class);
            context.refresh();

            assertThrows(NoSuchBeanDefinitionException.class, () -> context.getBean(PasswordResetMailer.class));
        }
    }
}
