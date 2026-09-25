package ai.gradpath.backend.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSenderImpl;

class SmtpMailerConfigTest {

    private final SmtpMailerConfig config = new SmtpMailerConfig();

    @Test
    void rejectsBlankHost() {
        assertThrows(IllegalStateException.class,
            () -> config.passwordResetJavaMailSender(" ", 587, "user", "pass", true, 5000, 5000, 5000));
    }

    @Test
    void rejectsZeroPort() {
        assertThrows(IllegalStateException.class,
            () -> config.passwordResetJavaMailSender("smtp.example.com", 0, "user", "pass", true, 5000, 5000, 5000));
    }

    @Test
    void rejectsNegativePort() {
        assertThrows(IllegalStateException.class,
            () -> config.passwordResetJavaMailSender("smtp.example.com", -1, "user", "pass", true, 5000, 5000, 5000));
    }

    @Test
    void rejectsBlankUsername() {
        assertThrows(IllegalStateException.class,
            () -> config.passwordResetJavaMailSender("smtp.example.com", 587, " ", "pass", true, 5000, 5000, 5000));
    }

    @Test
    void rejectsBlankPassword() {
        assertThrows(IllegalStateException.class,
            () -> config.passwordResetJavaMailSender("smtp.example.com", 587, "user", " ", true, 5000, 5000, 5000));
    }

    @Test
    void rejectsZeroConnectTimeout() {
        assertThrows(IllegalStateException.class,
            () -> config.passwordResetJavaMailSender("smtp.example.com", 587, "user", "pass", true, 0, 5000, 5000));
    }

    @Test
    void rejectsNegativeConnectTimeout() {
        assertThrows(IllegalStateException.class,
            () -> config.passwordResetJavaMailSender("smtp.example.com", 587, "user", "pass", true, -1, 5000, 5000));
    }

    @Test
    void rejectsZeroReadTimeout() {
        assertThrows(IllegalStateException.class,
            () -> config.passwordResetJavaMailSender("smtp.example.com", 587, "user", "pass", true, 5000, 0, 5000));
    }

    @Test
    void rejectsZeroWriteTimeout() {
        assertThrows(IllegalStateException.class,
            () -> config.passwordResetJavaMailSender("smtp.example.com", 587, "user", "pass", true, 5000, 5000, 0));
    }

    @Test
    void acceptsValidConfiguration() {
        config.passwordResetJavaMailSender("smtp.example.com", 587, "user", "pass", true, 5000, 5000, 5000);
    }

    @Test
    void whenTlsRequiredIsTrue_setsStarttlsRequired_notMerelyEnabled() {
        JavaMailSenderImpl sender = (JavaMailSenderImpl)
            config.passwordResetJavaMailSender("smtp.example.com", 587, "user", "pass", true, 5000, 5000, 5000);

        // "enable" alone is opportunistic (silently falls back to
        // plaintext if the server doesn't offer STARTTLS); "required"
        // makes the TLS upgrade mandatory. Both, plus certificate hostname
        // verification, must be set together when TLS is requested.
        assertEquals("true", sender.getJavaMailProperties().getProperty("mail.smtp.starttls.enable"));
        assertEquals("true", sender.getJavaMailProperties().getProperty("mail.smtp.starttls.required"));
        assertEquals("true", sender.getJavaMailProperties().getProperty("mail.smtp.ssl.checkserveridentity"));
    }

    @Test
    void whenTlsRequiredIsFalse_disablesStarttlsAndCertificateVerification() {
        JavaMailSenderImpl sender = (JavaMailSenderImpl)
            config.passwordResetJavaMailSender("smtp.example.com", 587, "user", "pass", false, 5000, 5000, 5000);

        assertEquals("false", sender.getJavaMailProperties().getProperty("mail.smtp.starttls.enable"));
        assertEquals("false", sender.getJavaMailProperties().getProperty("mail.smtp.starttls.required"));
        assertEquals("false", sender.getJavaMailProperties().getProperty("mail.smtp.ssl.checkserveridentity"));
    }

    @Test
    void setsConfiguredTimeouts() {
        JavaMailSenderImpl sender = (JavaMailSenderImpl)
            config.passwordResetJavaMailSender("smtp.example.com", 587, "user", "pass", true, 1111, 2222, 3333);

        assertEquals("1111", sender.getJavaMailProperties().getProperty("mail.smtp.connectiontimeout"));
        assertEquals("2222", sender.getJavaMailProperties().getProperty("mail.smtp.timeout"));
        assertEquals("3333", sender.getJavaMailProperties().getProperty("mail.smtp.writetimeout"));
    }
}
