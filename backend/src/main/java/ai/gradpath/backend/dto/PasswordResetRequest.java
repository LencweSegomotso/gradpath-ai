package ai.gradpath.backend.dto;

import jakarta.validation.constraints.NotBlank;

/** Request body for {@code POST /api/v1/auth/password-reset}. */
public record PasswordResetRequest(
    @NotBlank String email
) {
}
