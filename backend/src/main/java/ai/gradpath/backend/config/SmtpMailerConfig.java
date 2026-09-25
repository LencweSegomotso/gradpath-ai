package ai.gradpath.backend.config;

import java.util.Properties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/**
 * Builds the {@link JavaMailSender} used by {@code SmtpPasswordResetMailer}.
 * Only active under the explicit "smtp" profile (see
 * {@code LoggingPasswordResetMailer}'s "dev"/"test" gating) — no
 * environment currently activates "smtp", so this bean, and the real SMTP
 * credentials it requires, are not part of any environment's default
 * startup; activating it (and supplying real credentials) is a deliberate
 * future step, never automatic. Host, username, and password have no
 * defaults (mirrors {@code app.jwt.secret}'s existing "required secret, no
 * default" convention) so a misconfigured "smtp" activation fails fast at
 * startup rather than silently using an empty value.
 */
@Configuration
@Profile("smtp")
public class SmtpMailerConfig {

    @Bean
    public JavaMailSender passwordResetJavaMailSender(
        @Value("${app.mail.smtp.host}") String host,
        @Value("${app.mail.smtp.port:587}") int port,
        @Value("${app.mail.smtp.username}") String username,
        @Value("${app.mail.smtp.password}") String password,
        @Value("${app.mail.smtp.tls-required:true}") boolean tlsRequired,
        @Value("${app.mail.smtp.connect-timeout-ms:5000}") int connectTimeoutMs,
        @Value("${app.mail.smtp.read-timeout-ms:5000}") int readTimeoutMs,
        @Value("${app.mail.smtp.write-timeout-ms:5000}") int writeTimeoutMs
    ) {
        if (host == null || host.isBlank()) {
            throw new IllegalStateException("app.mail.smtp.host must not be blank");
        }
        if (port <= 0) {
            throw new IllegalStateException("app.mail.smtp.port must be positive");
        }
        if (username == null || username.isBlank()) {
            throw new IllegalStateException("app.mail.smtp.username must not be blank");
        }
        if (password == null || password.isBlank()) {
            throw new IllegalStateException("app.mail.smtp.password must not be blank");
        }
        if (connectTimeoutMs <= 0) {
            throw new IllegalStateException("app.mail.smtp.connect-timeout-ms must be positive");
        }
        if (readTimeoutMs <= 0) {
            throw new IllegalStateException("app.mail.smtp.read-timeout-ms must be positive");
        }
        if (writeTimeoutMs <= 0) {
            throw new IllegalStateException("app.mail.smtp.write-timeout-ms must be positive");
        }

        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(host);
        sender.setPort(port);
        sender.setUsername(username);
        sender.setPassword(password);

        Properties mailProperties = sender.getJavaMailProperties();
        mailProperties.put("mail.transport.protocol", "smtp");
        mailProperties.put("mail.smtp.auth", "true");
        // mail.smtp.starttls.enable alone is opportunistic: JavaMail only
        // upgrades to TLS if the server happens to advertise STARTTLS, and
        // silently falls back to a plaintext connection (leaking the
        // credentials set above) if it doesn't. mail.smtp.starttls.required
        // makes that upgrade mandatory — the send fails outright rather
        // than silently degrading to plaintext — and
        // mail.smtp.ssl.checkserveridentity verifies the server's
        // certificate hostname, so the "secure" connection can't be
        // silently intercepted by a mismatched certificate either. All
        // three are tied to the same tlsRequired flag: this project has no
        // supported way to send credentials over a deliberately
        // unencrypted connection.
        mailProperties.put("mail.smtp.starttls.enable", String.valueOf(tlsRequired));
        mailProperties.put("mail.smtp.starttls.required", String.valueOf(tlsRequired));
        mailProperties.put("mail.smtp.ssl.checkserveridentity", String.valueOf(tlsRequired));
        mailProperties.put("mail.smtp.connectiontimeout", String.valueOf(connectTimeoutMs));
        mailProperties.put("mail.smtp.timeout", String.valueOf(readTimeoutMs));
        mailProperties.put("mail.smtp.writetimeout", String.valueOf(writeTimeoutMs));

        return sender;
    }
}
