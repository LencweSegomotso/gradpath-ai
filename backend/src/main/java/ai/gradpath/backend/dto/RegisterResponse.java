package ai.gradpath.backend.dto;

import ai.gradpath.backend.entity.AccountStatus;
import ai.gradpath.backend.entity.UserRole;
import java.util.UUID;

/** Response body for {@code POST /api/v1/auth/register}, mirroring {@code AuthService.RegisteredUser}. */
public record RegisterResponse(
    UUID userId,
    String email,
    UserRole role,
    AccountStatus status
) {
}
