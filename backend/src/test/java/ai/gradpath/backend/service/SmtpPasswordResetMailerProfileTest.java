package ai.gradpath.backend.service;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import ai.gradpath.backend.config.SmtpMailerConfig;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;

/**
 * Proves {@link SmtpPasswordResetMailer}/{@link SmtpMailerConfig}'s
 * {@code @Profile("smtp")} is effective: registered only when "smtp" is
 * explicitly active, absent under "dev"/"test" (or any other profile) —
 * mirroring {@link LoggingPasswordResetMailerProfileTest}'s coverage of
 * the opposite side of the same {@link PasswordResetMailer} choice.
 */
class SmtpPasswordResetMailerProfileTest {

    @Test
    void isRegistered_whenSmtpProfileIsActive() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().setActiveProfiles("smtp");
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test-smtp-config", Map.of(
                "app.mail.smtp.host", "localhost",
                "app.mail.smtp.username", "user",
                "app.mail.smtp.password", "pass",
                "app.mail.smtp.from-address", "no-reply@gradpath.ai"
            )));
            context.register(SmtpMailerConfig.class, SmtpPasswordResetMailer.class);
            context.refresh();

            assertNotNull(context.getBean(PasswordResetMailer.class));
        }
    }

    @Test
    void isNotRegistered_whenSmtpProfileIsNotActive() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().setActiveProfiles("dev");
            context.register(SmtpMailerConfig.class, SmtpPasswordResetMailer.class);
            context.refresh();

            assertThrows(NoSuchBeanDefinitionException.class, () -> context.getBean(PasswordResetMailer.class));
        }
    }
}
