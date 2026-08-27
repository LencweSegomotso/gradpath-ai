package ai.gradpath.backend.security;

import ai.gradpath.backend.entity.UserRole;
import java.util.UUID;

/**
 * Typed authenticated principal placed on the Spring Security context by
 * {@code JwtAuthenticationFilter} after a bearer token is validated. Carries
 * only the claims already embedded in the access token — no database lookup
 * is performed per request.
 */
public record GradPathUserPrincipal(UUID userId, String email, UserRole role) {
}
