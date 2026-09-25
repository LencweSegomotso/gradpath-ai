package ai.gradpath.backend.service;

/**
 * Delivers the password-reset link/token to a user's email address. This is
 * the "Email" external service noted behind Spring Boot in
 * IMPLEMENTATION_PLAN.md Section 1's architecture diagram; two
 * implementations exist behind this interface (mirrors the AI-provider
 * abstraction pattern): {@link LoggingPasswordResetMailer} (dev/test only)
 * and {@link SmtpPasswordResetMailer} (the "smtp" profile only — not
 * activated by any environment's current configuration, so no environment
 * sends real email yet).
 *
 * <p><b>Must never throw.</b> {@link AuthService#requestPasswordReset} must
 * complete identically whether the account exists, is suspended, or email
 * delivery itself fails — a caller must never be able to distinguish
 * "no such account" from "account exists but delivery failed" via an
 * exception. Implementations must catch and safely log their own delivery
 * failures rather than propagate them.
 *
 * <p>Implementations must never log the raw token, any link built from it,
 * the recipient's password, or SMTP credentials — only {@link AuthService}
 * records that a reset was requested, via {@link AuditService}, and only
 * the user id and IP address.
 */
public interface PasswordResetMailer {

    void sendPasswordResetEmail(String email, String rawToken);
}
