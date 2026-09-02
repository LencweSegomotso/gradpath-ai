package ai.gradpath.backend.dto;

import ai.gradpath.backend.entity.AccountStatus;
import ai.gradpath.backend.entity.UserRole;
import java.util.UUID;

/** Response body for {@code POST /api/v1/auth/login} and {@code /refresh}, mirroring {@code AuthService.AuthResult}. */
public record AuthResponse(
    String accessToken,
    long expiresInSeconds,
    String refreshToken,
    UUID userId,
    String email,
    UserRole role,
    AccountStatus status
) {
}
