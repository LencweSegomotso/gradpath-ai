package ai.gradpath.backend.dto;

/**
 * Response body for {@code POST /api/v1/auth/password-reset}. {@code
 * message} is always the same fixed string, whether or not the email
 * belongs to an existing account — the response body alone never discloses
 * account existence. This says nothing about timing: the active-account
 * path does strictly more work (token issuance, a mailer call, an audit
 * write) than the no-such-account/suspended path, so a precise timing
 * measurement could still distinguish the two; no timing-safe behavior is
 * implemented.
 */
public record PasswordResetResponse(
    String message
) {
}
