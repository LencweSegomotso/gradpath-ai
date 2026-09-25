package ai.gradpath.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.icegreen.greenmail.configuration.GreenMailConfiguration;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetupTest;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.slf4j.LoggerFactory;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/**
 * Exercises {@link SmtpPasswordResetMailer} against a real, local, in-JVM
 * SMTP server (GreenMail) — no real mail provider is contacted, and no
 * real email is ever sent by these tests.
 */
class SmtpPasswordResetMailerTest {

    private static final String TEST_USERNAME = "smtp-test-user";
    private static final String TEST_PASSWORD = "smtp-test-password";
    private static final String FROM_ADDRESS = "no-reply@gradpath.ai";
    private static final String RESET_BASE_URL = "https://app.gradpath.ai/reset-password";

    @RegisterExtension
    static GreenMailExtension greenMail = new GreenMailExtension(ServerSetupTest.SMTP)
        .withConfiguration(GreenMailConfiguration.aConfig().withUser(TEST_USERNAME, TEST_PASSWORD));

    private ListAppender<ILoggingEvent> logAppender;

    @BeforeEach
    void attachLogAppender() {
        logAppender = new ListAppender<>();
        logAppender.start();
        ((Logger) LoggerFactory.getLogger(SmtpPasswordResetMailer.class)).addAppender(logAppender);
    }

    @AfterEach
    void detachLogAppender() {
        ((Logger) LoggerFactory.getLogger(SmtpPasswordResetMailer.class)).detachAppender(logAppender);
    }

    @Test
    void sendPasswordResetEmail_deliversMessageWithLinkContainingToken() throws Exception {
        SmtpPasswordResetMailer mailer =
            new SmtpPasswordResetMailer(workingMailSender(), FROM_ADDRESS, RESET_BASE_URL);

        mailer.sendPasswordResetEmail("student@example.com", "raw-token-value");

        MimeMessage[] received = greenMail.getReceivedMessages();
        assertEquals(1, received.length);
        MimeMessage message = received[0];
        assertEquals("student@example.com", message.getAllRecipients()[0].toString());
        assertEquals(FROM_ADDRESS, ((InternetAddress) message.getFrom()[0]).getAddress());
        assertEquals("Reset your GradPath AI password", message.getSubject());

        String body = GreenMailUtil.getBody(message);
        assertTrue(body.contains(RESET_BASE_URL + "?token=raw-token-value"), "body must contain the reset link");
        assertTrue(body.contains("expires"), "body should mention the link expires");
    }

    @Test
    void sendPasswordResetEmail_appendsTokenWithAmpersand_whenBaseUrlAlreadyHasQueryString() throws Exception {
        SmtpPasswordResetMailer mailer = new SmtpPasswordResetMailer(
            workingMailSender(), FROM_ADDRESS, RESET_BASE_URL + "?lang=en"
        );

        mailer.sendPasswordResetEmail("student@example.com", "raw-token-value");

        String body = GreenMailUtil.getBody(greenMail.getReceivedMessages()[0]);
        assertTrue(body.contains(RESET_BASE_URL + "?lang=en&token=raw-token-value"));
    }

    @Test
    void sendPasswordResetEmail_urlEncodesToken() throws Exception {
        SmtpPasswordResetMailer mailer =
            new SmtpPasswordResetMailer(workingMailSender(), FROM_ADDRESS, RESET_BASE_URL);

        mailer.sendPasswordResetEmail("student@example.com", "token with spaces & symbols");

        String body = GreenMailUtil.getBody(greenMail.getReceivedMessages()[0]);
        assertTrue(body.contains("token=token+with+spaces+%26+symbols"));
    }

    @Test
    void sendPasswordResetEmail_doesNotThrow_whenAuthenticationFails() {
        JavaMailSenderImpl wrongCredentials = workingMailSender();
        wrongCredentials.setPassword("the-real-smtp-secret");
        SmtpPasswordResetMailer mailer =
            new SmtpPasswordResetMailer(wrongCredentials, FROM_ADDRESS, RESET_BASE_URL);

        // Must not throw (PasswordResetMailer's contract): a delivery
        // failure must never surface as an exception that could distinguish
        // this outcome from "no such account" at the AuthService layer.
        mailer.sendPasswordResetEmail("student@example.com", "raw-token-value");

        assertEquals(0, greenMail.getReceivedMessages().length);
    }

    @Test
    void sendPasswordResetEmail_doesNotThrow_whenServerUnreachable() {
        JavaMailSenderImpl unreachable = new JavaMailSenderImpl();
        unreachable.setHost("localhost");
        unreachable.setPort(1); // nothing listens on port 1
        Properties props = unreachable.getJavaMailProperties();
        props.put("mail.smtp.connectiontimeout", "500");
        props.put("mail.smtp.timeout", "500");
        props.put("mail.smtp.writetimeout", "500");

        SmtpPasswordResetMailer mailer = new SmtpPasswordResetMailer(unreachable, FROM_ADDRESS, RESET_BASE_URL);

        mailer.sendPasswordResetEmail("student@example.com", "raw-token-value");
    }

    @Test
    void sendPasswordResetEmail_failureLogDoesNotContainCredentialsTokenOrLink() {
        JavaMailSenderImpl wrongCredentials = workingMailSender();
        wrongCredentials.setPassword("the-real-smtp-secret");
        SmtpPasswordResetMailer mailer =
            new SmtpPasswordResetMailer(wrongCredentials, FROM_ADDRESS, RESET_BASE_URL);

        mailer.sendPasswordResetEmail("student@example.com", "raw-token-value");

        List<String> logMessages = logAppender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
        assertTrue(logMessages.stream().anyMatch(m -> m.contains("delivery failed")), "must log the failure");
        for (String message : logMessages) {
            assertFalse(message.contains("the-real-smtp-secret"), "log must not contain the SMTP password");
            assertFalse(message.contains(TEST_USERNAME), "log must not contain the SMTP username");
            assertFalse(message.contains("raw-token-value"), "log must not contain the raw reset token");
            assertFalse(message.contains(RESET_BASE_URL), "log must not contain the reset link");
        }
    }

    @Test
    void sendPasswordResetEmail_successLogDoesNotContainTokenOrLink() {
        SmtpPasswordResetMailer mailer =
            new SmtpPasswordResetMailer(workingMailSender(), FROM_ADDRESS, RESET_BASE_URL);

        mailer.sendPasswordResetEmail("student@example.com", "raw-token-value");

        List<String> logMessages = logAppender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
        for (String message : logMessages) {
            assertFalse(message.contains("raw-token-value"), "log must not contain the raw reset token");
            assertFalse(message.contains(RESET_BASE_URL), "log must not contain the reset link");
        }
    }

    @Test
    void sendPasswordResetEmail_logsAtMostWarnLevel_neverStackTrace() {
        JavaMailSenderImpl wrongCredentials = workingMailSender();
        wrongCredentials.setPassword("the-real-smtp-secret");
        SmtpPasswordResetMailer mailer =
            new SmtpPasswordResetMailer(wrongCredentials, FROM_ADDRESS, RESET_BASE_URL);

        mailer.sendPasswordResetEmail("student@example.com", "raw-token-value");

        for (ILoggingEvent event : logAppender.list) {
            assertTrue(event.getLevel().isGreaterOrEqual(Level.INFO));
            assertNull(event.getThrowableProxy(), "must not attach the raw exception/stack trace");
        }
    }

    @Test
    void constructor_throwsIllegalStateException_whenMailSenderIsNull() {
        assertThrows(
            IllegalStateException.class,
            () -> new SmtpPasswordResetMailer(null, FROM_ADDRESS, RESET_BASE_URL)
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenFromAddressIsBlank() {
        assertThrows(
            IllegalStateException.class,
            () -> new SmtpPasswordResetMailer(workingMailSender(), " ", RESET_BASE_URL)
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenResetBaseUrlIsBlank() {
        assertThrows(
            IllegalStateException.class,
            () -> new SmtpPasswordResetMailer(workingMailSender(), FROM_ADDRESS, " ")
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenResetBaseUrlIsMalformed() {
        assertThrows(
            IllegalStateException.class,
            () -> new SmtpPasswordResetMailer(workingMailSender(), FROM_ADDRESS, "not a valid url with spaces")
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenResetBaseUrlHasNoHost() {
        assertThrows(
            IllegalStateException.class,
            () -> new SmtpPasswordResetMailer(workingMailSender(), FROM_ADDRESS, "https:///reset-password")
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenResetBaseUrlUsesUntrustedScheme() {
        assertThrows(
            IllegalStateException.class,
            () -> new SmtpPasswordResetMailer(
                workingMailSender(), FROM_ADDRESS, "javascript:alert(document.cookie)"
            )
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenResetBaseUrlUsesFtpScheme() {
        assertThrows(
            IllegalStateException.class,
            () -> new SmtpPasswordResetMailer(workingMailSender(), FROM_ADDRESS, "ftp://files.example.com/reset")
        );
    }

    @Test
    void constructor_acceptsHttpsResetBaseUrl() {
        new SmtpPasswordResetMailer(workingMailSender(), FROM_ADDRESS, "https://app.gradpath.ai/reset-password");
    }

    @Test
    void constructor_acceptsHttpResetBaseUrl() {
        new SmtpPasswordResetMailer(workingMailSender(), FROM_ADDRESS, "http://localhost:5173/reset-password");
    }

    private JavaMailSenderImpl workingMailSender() {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost("localhost");
        sender.setPort(greenMail.getSmtp().getPort());
        sender.setUsername(TEST_USERNAME);
        sender.setPassword(TEST_PASSWORD);
        Properties props = sender.getJavaMailProperties();
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.starttls.enable", "false");
        props.put("mail.smtp.connectiontimeout", "2000");
        props.put("mail.smtp.timeout", "2000");
        props.put("mail.smtp.writetimeout", "2000");
        return sender;
    }
}
