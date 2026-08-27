package ai.gradpath.backend.dto;

import java.time.Instant;

/**
 * Consistent API error envelope returned for every failed request, per
 * IMPLEMENTATION_PLAN.md Section 11. {@code message} must always be a safe,
 * user-facing string — internal exception details and stack traces must
 * never be placed in this field.
 */
public record ApiError(
    Instant timestamp,
    int status,
    String error,
    String message,
    String path
) {
}
