package ai.gradpath.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;

import ai.gradpath.backend.entity.PasswordResetToken;
import ai.gradpath.backend.entity.RefreshToken;
import ai.gradpath.backend.entity.User;
import ai.gradpath.backend.repository.PasswordResetTokenRepository;
import ai.gradpath.backend.repository.RefreshTokenRepository;
import ai.gradpath.backend.repository.UserRepository;
import ai.gradpath.backend.service.RefreshTokenService.IssuedToken;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Proves {@link AuthService#resetPassword}'s {@code @Transactional}
 * boundary actually rolls back at the database, not merely that a mocked
 * downstream call is skipped. Unlike a repository-level test (which only
 * shows a single write succeeds or fails) or a fully-mocked service test
 * (which only shows method-call ordering), this boots the real Spring
 * context against a real Postgres container with the real {@link
 * RefreshTokenService} — so revocation genuinely executes and genuinely
 * revokes a real refresh token row — and mocks only {@link AuditService}
 * to fail on the method's very last call, after every other write
 * (password change, token consumption, other-token invalidation, refresh
 * token revocation) has already happened for real. Re-reading the
 * affected rows through fresh repository calls made AFTER {@code
 * resetPassword} has fully returned (its transaction has therefore already
 * committed or rolled back) proves every one of those writes was undone
 * together, not just that a downstream call was skipped.
 */
@SpringBootTest
@Testcontainers
class AuthServiceResetPasswordRollbackTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16.14-alpine");

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private RefreshTokenService refreshTokenService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private AuditService auditService;

    @Test
    void resetPassword_rollsBackEverything_whenFailureOccursAfterRealRefreshTokenRevocation() {
        String originalHash = passwordEncoder.encode("originalPassword123");
        User user = userRepository.save(User.registeredStudent("rollback-test@example.com", originalHash));

        String rawToken = "raw-rollback-test-token";
        String otherRawToken = "raw-other-outstanding-token";
        Instant now = Instant.now();
        PasswordResetToken token = passwordResetTokenRepository.save(
            PasswordResetToken.issue(user.getUserId(), sha256Base64(rawToken), now, now.plusSeconds(1800))
        );
        PasswordResetToken otherToken = passwordResetTokenRepository.save(
            PasswordResetToken.issue(user.getUserId(), sha256Base64(otherRawToken), now, now.plusSeconds(1800))
        );

        // Real RefreshTokenService: this issues a genuine refresh_token row
        // that resetPassword's real revocation call must actually revoke
        // before the injected failure below undoes it.
        IssuedToken issuedRefreshToken = refreshTokenService.issue(user.getUserId());

        // Fails on resetPassword's very last call (audit write for
        // PASSWORD_RESET_COMPLETED) — i.e. strictly after the real
        // refreshTokenService.revokeAllForUser(...) has already run and
        // revoked the token above.
        doThrow(new RuntimeException("simulated audit failure"))
            .when(auditService).record(any(), eq("PASSWORD_RESET_COMPLETED"), any(), any(), any(), any());

        assertThrows(
            RuntimeException.class,
            () -> authService.resetPassword(rawToken, "newPassword123", "127.0.0.1")
        );

        User reloadedUser = userRepository.findById(user.getUserId()).orElseThrow();
        assertTrue(
            passwordEncoder.matches("originalPassword123", reloadedUser.getPasswordHash()),
            "password change must have rolled back"
        );

        PasswordResetToken reloadedToken =
            passwordResetTokenRepository.findByTokenHash(sha256Base64(rawToken)).orElseThrow();
        assertNull(reloadedToken.getUsedAt(), "consumed token's usedAt must have rolled back");

        PasswordResetToken reloadedOtherToken =
            passwordResetTokenRepository.findByTokenHash(sha256Base64(otherRawToken)).orElseThrow();
        assertNull(reloadedOtherToken.getUsedAt(), "other outstanding token's invalidation must have rolled back");

        List<RefreshToken> stillActive = refreshTokenRepository.findByUserIdAndRevokedAtIsNull(user.getUserId());
        assertEquals(1, stillActive.size(), "refresh token revocation must have rolled back");
        assertEquals(issuedRefreshToken.entity().getTokenId(), stillActive.get(0).getTokenId());
    }

    private static String sha256Base64(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hashed);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 must be available", e);
        }
    }
}
