package ai.gradpath.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request body for {@code POST /api/v1/auth/register}. */
public record RegisterRequest(
    @NotBlank String email,
    @NotBlank @Size(min = 8, max = 64) String password
) {
}
