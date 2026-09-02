package ai.gradpath.backend.dto;

import ai.gradpath.backend.entity.AccountStatus;
import ai.gradpath.backend.entity.UserRole;
import java.util.UUID;

/** Response body for {@code GET /api/v1/auth/me}, mirroring {@code AuthService.CurrentUser}. */
public record CurrentUserResponse(
    UUID userId,
    String email,
    UserRole role,
    AccountStatus status
) {
}
