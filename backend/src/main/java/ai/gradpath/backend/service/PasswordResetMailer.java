package ai.gradpath.backend.service;

/**
 * Delivers the password-reset link/token to a user's email address. This is
 * the "Email" external service noted behind Spring Boot in
 * IMPLEMENTATION_PLAN.md Section 1's architecture diagram; no concrete
 * SMTP/SES provider is selected yet, so {@link LoggingPasswordResetMailer}
 * is the only implementation for now (mirrors the AI-provider abstraction
 * pattern: a real provider can be added later behind this same interface).
 *
 * <p>Implementations must never log the raw token or the recipient's
 * password — only {@link AuthService} records that a reset was requested,
 * via {@link AuditService}, and only the user id and IP address.
 */
public interface PasswordResetMailer {

    void sendPasswordResetEmail(String email, String rawToken);
}
