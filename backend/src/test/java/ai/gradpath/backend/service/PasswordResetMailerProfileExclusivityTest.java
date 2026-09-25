package ai.gradpath.backend.service;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import ai.gradpath.backend.config.SmtpMailerConfig;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;

/**
 * Both {@link LoggingPasswordResetMailer} and {@link
 * SmtpPasswordResetMailer} are registered in the same context in every
 * test here — this is the scenario the individual
 * {@link LoggingPasswordResetMailerProfileTest} and
 * {@link SmtpPasswordResetMailerProfileTest} classes cannot cover on their
 * own, since each registers only one mailer class. Activating "dev,smtp"
 * or "test,smtp" together (a plausible way to test the real mailer without
 * editing {@code application.yml}) must select exactly one
 * {@link PasswordResetMailer} bean — the SMTP one — never both, and never
 * neither. Without {@link LoggingPasswordResetMailer}'s {@code & !smtp}
 * profile-expression carve-out, both beans would register together and
 * {@code AuthService}'s constructor injection would fail with
 * {@code NoUniqueBeanDefinitionException}.
 */
class PasswordResetMailerProfileExclusivityTest {

    @Test
    void devAndSmtpTogether_selectsOnlyTheSmtpMailer() {
        try (AnnotationConfigApplicationContext context = smtpConfiguredContext("dev", "smtp")) {
            assertInstanceOf(SmtpPasswordResetMailer.class, context.getBean(PasswordResetMailer.class));
        }
    }

    @Test
    void testAndSmtpTogether_selectsOnlyTheSmtpMailer() {
        try (AnnotationConfigApplicationContext context = smtpConfiguredContext("test", "smtp")) {
            assertInstanceOf(SmtpPasswordResetMailer.class, context.getBean(PasswordResetMailer.class));
        }
    }

    @Test
    void devTestAndSmtpTogether_selectsOnlyTheSmtpMailer() {
        try (AnnotationConfigApplicationContext context = smtpConfiguredContext("dev", "test", "smtp")) {
            assertInstanceOf(SmtpPasswordResetMailer.class, context.getBean(PasswordResetMailer.class));
        }
    }

    @Test
    void devAndTestTogetherWithoutSmtp_selectsOnlyTheLoggingMailer() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().setActiveProfiles("dev", "test");
            context.register(LoggingPasswordResetMailer.class, SmtpMailerConfig.class, SmtpPasswordResetMailer.class);
            context.refresh();

            assertInstanceOf(LoggingPasswordResetMailer.class, context.getBean(PasswordResetMailer.class));
        }
    }

    @Test
    void smtpAlone_selectsOnlyTheSmtpMailer() {
        try (AnnotationConfigApplicationContext context = smtpConfiguredContext("smtp")) {
            assertInstanceOf(SmtpPasswordResetMailer.class, context.getBean(PasswordResetMailer.class));
        }
    }

    @Test
    void noRelevantProfileActive_registersNoMailerAtAll() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().setActiveProfiles("prod");
            context.register(LoggingPasswordResetMailer.class, SmtpMailerConfig.class, SmtpPasswordResetMailer.class);
            context.refresh();

            assertThrows(NoSuchBeanDefinitionException.class, () -> context.getBean(PasswordResetMailer.class));
        }
    }

    private static AnnotationConfigApplicationContext smtpConfiguredContext(String... profiles) {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.getEnvironment().setActiveProfiles(profiles);
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test-smtp-config", Map.of(
            "app.mail.smtp.host", "localhost",
            "app.mail.smtp.username", "user",
            "app.mail.smtp.password", "pass",
            "app.mail.smtp.from-address", "no-reply@gradpath.ai"
        )));
        context.register(LoggingPasswordResetMailer.class, SmtpMailerConfig.class, SmtpPasswordResetMailer.class);
        context.refresh();
        return context;
    }
}
