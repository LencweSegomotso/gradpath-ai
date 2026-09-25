package ai.gradpath.backend.service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/**
 * Real SMTP {@link PasswordResetMailer}, active whenever the "smtp" profile
 * is active (see {@link ai.gradpath.backend.config.SmtpMailerConfig}) —
 * unconditionally, regardless of what other profiles are also active. This
 * is deliberate: {@link LoggingPasswordResetMailer}'s own {@code @Profile}
 * carries a matching {@code & !smtp} exclusion, so activating "smtp"
 * alongside "dev"/"test" always selects this mailer and never both (see
 * that class's javadoc for why unconditional coexistence would otherwise
 * break {@code AuthService}'s constructor injection). No environment
 * currently activates "smtp", so this class exists and is tested but does
 * not send real email yet.
 *
 * <p>The reset link is built entirely from {@code resetBaseUrl} — a
 * configured, trusted frontend URL — never from any inbound HTTP request.
 * This class has no access to an {@code HttpServletRequest} at all, so a
 * client-supplied {@code Host} header can never influence the link.
 *
 * <p>Never logs the raw token, the constructed link, or SMTP credentials.
 * Never throws (see {@link PasswordResetMailer}'s contract): a delivery
 * failure is caught and logged here, generically, rather than propagated.
 */
@Component
@Profile("smtp")
public class SmtpPasswordResetMailer implements PasswordResetMailer {

    private static final Logger log = LoggerFactory.getLogger(SmtpPasswordResetMailer.class);

    private final JavaMailSender mailSender;
    private final String fromAddress;
    private final String resetBaseUrl;

    public SmtpPasswordResetMailer(
        JavaMailSender mailSender,
        @Value("${app.mail.smtp.from-address}") String fromAddress,
        @Value("${app.frontend.password-reset-url:http://localhost:5173/reset-password}") String resetBaseUrl
    ) {
        if (mailSender == null) {
            throw new IllegalStateException("mailSender must not be null");
        }
        if (fromAddress == null || fromAddress.isBlank()) {
            throw new IllegalStateException("app.mail.smtp.from-address must not be blank");
        }
        if (resetBaseUrl == null || resetBaseUrl.isBlank()) {
            throw new IllegalStateException("app.frontend.password-reset-url must not be blank");
        }
        validateResetBaseUrl(resetBaseUrl);
        this.mailSender = mailSender;
        this.fromAddress = fromAddress;
        this.resetBaseUrl = resetBaseUrl;
    }

    /**
     * Fails fast at startup, not at send time, if {@code app.frontend
     * .password-reset-url} is malformed or uses an untrusted scheme — this
     * is the one input to the reset link that a misconfiguration (not a
     * request) controls, so it is validated once here rather than per
     * email.
     */
    private static void validateResetBaseUrl(String resetBaseUrl) {
        URI uri;
        try {
            uri = new URI(resetBaseUrl);
        } catch (URISyntaxException e) {
            throw new IllegalStateException("app.frontend.password-reset-url is not a valid URI", e);
        }
        String scheme = uri.getScheme();
        if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))) {
            throw new IllegalStateException(
                "app.frontend.password-reset-url must use http or https, got: " + scheme
            );
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new IllegalStateException("app.frontend.password-reset-url must include a host");
        }
    }

    @Override
    public void sendPasswordResetEmail(String email, String rawToken) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, StandardCharsets.UTF_8.name());
            helper.setFrom(fromAddress);
            helper.setTo(email);
            helper.setSubject("Reset your GradPath AI password");
            helper.setText(buildBody(rawToken), false);
            mailSender.send(message);
            log.info("Password reset email dispatched.");
        } catch (MessagingException | MailException e) {
            // Never rethrown (PasswordResetMailer must not throw) and never
            // logs e.getMessage(): some SMTP failure messages can echo back
            // parts of the request (e.g. the recipient address).
            log.warn("Password reset email delivery failed: {}", e.getClass().getSimpleName());
        }
    }

    private String buildBody(String rawToken) {
        return "We received a request to reset your GradPath AI password.\n\n"
            + "If you made this request, use the link below to choose a new password. "
            + "This link expires shortly and can only be used once.\n\n"
            + buildResetLink(rawToken)
            + "\n\nIf you did not request a password reset, you can safely ignore this email.";
    }

    private String buildResetLink(String rawToken) {
        String encodedToken = URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
        String separator = resetBaseUrl.contains("?") ? "&" : "?";
        return resetBaseUrl + separator + "token=" + encodedToken;
    }
}
