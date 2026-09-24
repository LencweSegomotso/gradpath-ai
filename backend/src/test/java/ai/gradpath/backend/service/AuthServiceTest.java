package ai.gradpath.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ai.gradpath.backend.entity.AccountStatus;
import ai.gradpath.backend.entity.PasswordResetToken;
import ai.gradpath.backend.entity.RefreshToken;
import ai.gradpath.backend.entity.User;
import ai.gradpath.backend.entity.UserRole;
import ai.gradpath.backend.exception.DuplicateEmailException;
import ai.gradpath.backend.exception.InvalidCredentialsException;
import ai.gradpath.backend.exception.InvalidOrExpiredTokenException;
import ai.gradpath.backend.exception.InvalidResetTokenException;
import ai.gradpath.backend.exception.RateLimitExceededException;
import ai.gradpath.backend.repository.UserRepository;
import ai.gradpath.backend.security.InMemoryRateLimiter;
import ai.gradpath.backend.security.JwtService;
import ai.gradpath.backend.security.RateLimiter;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    @Mock
    private RefreshTokenService refreshTokenService;

    @Mock
    private AuditService auditService;

    @Mock
    private RateLimiter rateLimiter;

    @Mock
    private PasswordResetTokenService passwordResetTokenService;

    @Mock
    private PasswordResetMailer passwordResetMailer;

    private Clock clock;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        clock = Clock.fixed(NOW, ZoneOffset.UTC);
        lenient().when(rateLimiter.tryConsume(any())).thenReturn(true);
        authService = new AuthService(
            userRepository, passwordEncoder, jwtService, refreshTokenService, auditService, rateLimiter,
            passwordResetTokenService, passwordResetMailer, clock
        );
    }

    @Test
    void register_createsStudentUser_andReturnsRegisteredUser() {
        when(userRepository.existsByEmail("student@example.com")).thenReturn(false);
        when(passwordEncoder.encode("password123")).thenReturn("hashed");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        AuthService.RegisteredUser result = authService.register("student@example.com", "password123", "127.0.0.1");

        assertEquals("student@example.com", result.email());
        assertEquals(UserRole.STUDENT, result.role());
        assertEquals(AccountStatus.ACTIVE, result.status());
    }

    @Test
    void register_normalizesEmailBeforeExistenceCheck() {
        when(userRepository.existsByEmail("student@example.com")).thenReturn(false);
        when(passwordEncoder.encode(any())).thenReturn("hashed");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        authService.register("Student@Example.com", "password123", "127.0.0.1");

        verify(userRepository).existsByEmail("student@example.com");
    }

    @Test
    void register_throwsDuplicateEmailException_whenEmailAlreadyExists() {
        when(userRepository.existsByEmail("student@example.com")).thenReturn(true);

        assertThrows(
            DuplicateEmailException.class,
            () -> authService.register("student@example.com", "password123", "127.0.0.1")
        );
    }

    @Test
    void register_throwsDuplicateEmailException_whenSaveHitsUniqueConstraint() {
        when(userRepository.existsByEmail("student@example.com")).thenReturn(false);
        when(passwordEncoder.encode(any())).thenReturn("hashed");
        when(userRepository.save(any(User.class))).thenThrow(new DataIntegrityViolationException("dup"));

        assertThrows(
            DuplicateEmailException.class,
            () -> authService.register("student@example.com", "password123", "127.0.0.1")
        );
    }

    @Test
    void register_throwsIllegalArgumentException_whenPasswordTooShort() {
        assertThrows(
            IllegalArgumentException.class,
            () -> authService.register("student@example.com", "short", "127.0.0.1")
        );
    }

    @Test
    void register_throwsIllegalArgumentException_whenPasswordTooLong() {
        String tooLong = "a".repeat(65);

        assertThrows(
            IllegalArgumentException.class,
            () -> authService.register("student@example.com", tooLong, "127.0.0.1")
        );
    }

    @Test
    void register_throwsIllegalArgumentException_whenPasswordBlank() {
        assertThrows(
            IllegalArgumentException.class,
            () -> authService.register("student@example.com", "   ", "127.0.0.1")
        );
    }

    @Test
    void login_returnsAuthResult_onValidCredentials() {
        User user = User.registeredStudent("student@example.com", "hashed-password");
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password123", "hashed-password")).thenReturn(true);
        when(jwtService.issueAccessToken(any(), eq("student@example.com"), eq(UserRole.STUDENT)))
            .thenReturn("access-token");
        when(jwtService.getAccessTokenTtl()).thenReturn(Duration.ofMinutes(15));
        when(refreshTokenService.issue(any()))
            .thenReturn(new RefreshTokenService.IssuedToken("raw-refresh-token", mock(RefreshToken.class)));

        AuthService.AuthResult result = authService.login("student@example.com", "password123", "127.0.0.1");

        assertEquals("access-token", result.accessToken());
        assertEquals("raw-refresh-token", result.refreshToken());
        assertEquals(900, result.expiresInSeconds());
        assertEquals(UserRole.STUDENT, result.role());
    }

    @Test
    void login_throwsInvalidCredentialsException_whenEmailNotFound() {
        when(userRepository.findByEmail("unknown@example.com")).thenReturn(Optional.empty());

        assertThrows(
            InvalidCredentialsException.class,
            () -> authService.login("unknown@example.com", "password123", "127.0.0.1")
        );
    }

    @Test
    void login_throwsInvalidCredentialsException_whenPasswordWrong() {
        User user = User.registeredStudent("student@example.com", "hashed-password");
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong-password", "hashed-password")).thenReturn(false);

        assertThrows(
            InvalidCredentialsException.class,
            () -> authService.login("student@example.com", "wrong-password", "127.0.0.1")
        );
    }

    @Test
    void login_throwsInvalidCredentialsException_whenAccountSuspended() {
        User user = User.registeredStudent("student@example.com", "hashed-password");
        user.setStatus(AccountStatus.SUSPENDED);
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password123", "hashed-password")).thenReturn(true);

        assertThrows(
            InvalidCredentialsException.class,
            () -> authService.login("student@example.com", "password123", "127.0.0.1")
        );
    }

    @Test
    @SuppressWarnings("unchecked")
    void login_recordsAuditLog_onFailure() {
        when(userRepository.findByEmail("unknown@example.com")).thenReturn(Optional.empty());

        assertThrows(
            InvalidCredentialsException.class,
            () -> authService.login("unknown@example.com", "password123", "127.0.0.1")
        );

        ArgumentCaptor<Map<String, Object>> metadataCaptor = ArgumentCaptor.forClass(Map.class);
        verify(auditService).record(
            isNull(), eq("LOGIN_FAILED"), eq("USER"), isNull(), metadataCaptor.capture(), eq("127.0.0.1")
        );
        assertEquals("invalid_credentials", metadataCaptor.getValue().get("reason"));
        assertFalse(metadataCaptor.getValue().containsValue("password123"));
    }

    @Test
    void refresh_returnsNewAuthResult_onValidToken() {
        UUID userId = UUID.randomUUID();
        User user = User.registeredStudent("student@example.com", "hashed");
        RefreshToken oldToken = RefreshToken.issue(userId, "old-hash", NOW.minusSeconds(10), NOW.plusSeconds(1000));

        when(refreshTokenService.findByRawToken("raw-old-token")).thenReturn(Optional.of(oldToken));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(refreshTokenService.rotate(oldToken))
            .thenReturn(new RefreshTokenService.IssuedToken("raw-new-token", mock(RefreshToken.class)));
        when(jwtService.issueAccessToken(any(), eq("student@example.com"), eq(UserRole.STUDENT)))
            .thenReturn("new-access-token");
        when(jwtService.getAccessTokenTtl()).thenReturn(Duration.ofMinutes(15));

        AuthService.AuthResult result = authService.refresh("raw-old-token", "127.0.0.1");

        assertEquals("new-access-token", result.accessToken());
        assertEquals("raw-new-token", result.refreshToken());
    }

    @Test
    void refresh_throwsInvalidOrExpiredTokenException_whenTokenNotFound() {
        when(refreshTokenService.findByRawToken("bad-token")).thenReturn(Optional.empty());

        assertThrows(
            InvalidOrExpiredTokenException.class,
            () -> authService.refresh("bad-token", "127.0.0.1")
        );
    }

    @Test
    void refresh_throwsInvalidOrExpiredTokenException_andRevokesAllTokens_whenReuseDetected() {
        UUID userId = UUID.randomUUID();
        RefreshToken revokedToken =
            RefreshToken.issue(userId, "reused-hash", NOW.minusSeconds(100), NOW.plusSeconds(1000));
        revokedToken.revoke(NOW.minusSeconds(50));

        when(refreshTokenService.findByRawToken("reused-token")).thenReturn(Optional.of(revokedToken));

        assertThrows(
            InvalidOrExpiredTokenException.class,
            () -> authService.refresh("reused-token", "127.0.0.1")
        );

        verify(refreshTokenService).revokeAllForUser(userId);
        verify(auditService).record(
            eq(userId), eq("REFRESH_TOKEN_REUSE_DETECTED"), eq("REFRESH_TOKEN"), any(), isNull(), eq("127.0.0.1")
        );
    }

    @Test
    void refresh_throwsInvalidOrExpiredTokenException_whenTokenExpired() {
        UUID userId = UUID.randomUUID();
        RefreshToken expiredToken = RefreshToken.issue(
            userId, "expired-hash", NOW.minus(10, ChronoUnit.DAYS), NOW.minus(3, ChronoUnit.DAYS)
        );

        when(refreshTokenService.findByRawToken("expired-token")).thenReturn(Optional.of(expiredToken));

        assertThrows(
            InvalidOrExpiredTokenException.class,
            () -> authService.refresh("expired-token", "127.0.0.1")
        );
    }

    @Test
    void refresh_throwsInvalidOrExpiredTokenException_whenUserSuspended() {
        UUID userId = UUID.randomUUID();
        RefreshToken token = RefreshToken.issue(userId, "hash", NOW.minusSeconds(10), NOW.plusSeconds(1000));
        User user = User.registeredStudent("student@example.com", "hashed");
        user.setStatus(AccountStatus.SUSPENDED);

        when(refreshTokenService.findByRawToken("token")).thenReturn(Optional.of(token));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        assertThrows(
            InvalidOrExpiredTokenException.class,
            () -> authService.refresh("token", "127.0.0.1")
        );
    }

    @Test
    void logout_revokesAllTokensForUser() {
        UUID userId = UUID.randomUUID();

        authService.logout(userId);

        verify(refreshTokenService).revokeAllForUser(userId);
    }

    @Test
    void me_returnsCurrentUser_forExistingUser() {
        UUID userId = UUID.randomUUID();
        User user = User.registeredStudent("student@example.com", "hashed");
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        AuthService.CurrentUser result = authService.me(userId);

        assertEquals("student@example.com", result.email());
        assertEquals(UserRole.STUDENT, result.role());
        assertEquals(AccountStatus.ACTIVE, result.status());
    }

    @Test
    void constructor_throwsIllegalStateException_whenUserRepositoryIsNull() {
        assertThrows(
            IllegalStateException.class,
            () -> new AuthService(
                null, passwordEncoder, jwtService, refreshTokenService, auditService, rateLimiter,
                passwordResetTokenService, passwordResetMailer, clock
            )
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenPasswordEncoderIsNull() {
        assertThrows(
            IllegalStateException.class,
            () -> new AuthService(
                userRepository, null, jwtService, refreshTokenService, auditService, rateLimiter,
                passwordResetTokenService, passwordResetMailer, clock
            )
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenJwtServiceIsNull() {
        assertThrows(
            IllegalStateException.class,
            () -> new AuthService(
                userRepository, passwordEncoder, null, refreshTokenService, auditService, rateLimiter,
                passwordResetTokenService, passwordResetMailer, clock
            )
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenRefreshTokenServiceIsNull() {
        assertThrows(
            IllegalStateException.class,
            () -> new AuthService(
                userRepository, passwordEncoder, jwtService, null, auditService, rateLimiter,
                passwordResetTokenService, passwordResetMailer, clock
            )
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenAuditServiceIsNull() {
        assertThrows(
            IllegalStateException.class,
            () -> new AuthService(
                userRepository, passwordEncoder, jwtService, refreshTokenService, null, rateLimiter,
                passwordResetTokenService, passwordResetMailer, clock
            )
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenRateLimiterIsNull() {
        assertThrows(
            IllegalStateException.class,
            () -> new AuthService(
                userRepository, passwordEncoder, jwtService, refreshTokenService, auditService, null,
                passwordResetTokenService, passwordResetMailer, clock
            )
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenPasswordResetTokenServiceIsNull() {
        assertThrows(
            IllegalStateException.class,
            () -> new AuthService(
                userRepository, passwordEncoder, jwtService, refreshTokenService, auditService, rateLimiter,
                null, passwordResetMailer, clock
            )
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenPasswordResetMailerIsNull() {
        assertThrows(
            IllegalStateException.class,
            () -> new AuthService(
                userRepository, passwordEncoder, jwtService, refreshTokenService, auditService, rateLimiter,
                passwordResetTokenService, null, clock
            )
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenClockIsNull() {
        assertThrows(
            IllegalStateException.class,
            () -> new AuthService(
                userRepository, passwordEncoder, jwtService, refreshTokenService, auditService, rateLimiter,
                passwordResetTokenService, passwordResetMailer, null
            )
        );
    }

    @Test
    void register_allowsRequest_whenWithinRateLimit() {
        when(userRepository.existsByEmail("student@example.com")).thenReturn(false);
        when(passwordEncoder.encode(any())).thenReturn("hashed");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        authService.register("student@example.com", "password123", "127.0.0.1");

        verify(rateLimiter).tryConsume("register:127.0.0.1");
    }

    @Test
    void register_throwsRateLimitExceededException_whenLimitExceeded() {
        when(rateLimiter.tryConsume("register:127.0.0.1")).thenReturn(false);

        assertThrows(
            RateLimitExceededException.class,
            () -> authService.register("student@example.com", "password123", "127.0.0.1")
        );
    }

    @Test
    void login_allowsRequest_whenWithinRateLimit() {
        User user = User.registeredStudent("student@example.com", "hashed-password");
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password123", "hashed-password")).thenReturn(true);
        when(jwtService.issueAccessToken(any(), eq("student@example.com"), eq(UserRole.STUDENT)))
            .thenReturn("access-token");
        when(jwtService.getAccessTokenTtl()).thenReturn(Duration.ofMinutes(15));
        when(refreshTokenService.issue(any()))
            .thenReturn(new RefreshTokenService.IssuedToken("raw-refresh-token", mock(RefreshToken.class)));

        authService.login("student@example.com", "password123", "127.0.0.1");

        verify(rateLimiter).tryConsume("login:127.0.0.1");
    }

    @Test
    void login_throwsRateLimitExceededException_whenLimitExceeded() {
        when(rateLimiter.tryConsume("login:127.0.0.1")).thenReturn(false);

        assertThrows(
            RateLimitExceededException.class,
            () -> authService.login("student@example.com", "password123", "127.0.0.1")
        );
    }

    @Test
    void registerAndLogin_rateLimitKeysAreIndependent_soExceedingOneDoesNotBlockTheOther() {
        when(rateLimiter.tryConsume("register:127.0.0.1")).thenReturn(false);
        when(rateLimiter.tryConsume("login:127.0.0.1")).thenReturn(true);
        User user = User.registeredStudent("student@example.com", "hashed-password");
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password123", "hashed-password")).thenReturn(true);
        when(jwtService.issueAccessToken(any(), eq("student@example.com"), eq(UserRole.STUDENT)))
            .thenReturn("access-token");
        when(jwtService.getAccessTokenTtl()).thenReturn(Duration.ofMinutes(15));
        when(refreshTokenService.issue(any()))
            .thenReturn(new RefreshTokenService.IssuedToken("raw-refresh-token", mock(RefreshToken.class)));

        assertThrows(
            RateLimitExceededException.class,
            () -> authService.register("student@example.com", "password123", "127.0.0.1")
        );
        AuthService.AuthResult result = authService.login("student@example.com", "password123", "127.0.0.1");

        assertEquals("access-token", result.accessToken());
    }

    @Test
    void login_ratesLimitedWithRealLimiter_thenAllowsAgainAfterWindowExpires() {
        MutableClock mutableClock = new MutableClock(NOW);
        RateLimiter realLimiter = new InMemoryRateLimiter(1, Duration.ofMinutes(15), mutableClock);
        AuthService serviceWithRealLimiter = new AuthService(
            userRepository, passwordEncoder, jwtService, refreshTokenService, auditService, realLimiter,
            passwordResetTokenService, passwordResetMailer, mutableClock
        );
        when(userRepository.findByEmail("unknown@example.com")).thenReturn(Optional.empty());

        assertThrows(
            InvalidCredentialsException.class,
            () -> serviceWithRealLimiter.login("unknown@example.com", "password123", "203.0.113.1")
        );

        assertThrows(
            RateLimitExceededException.class,
            () -> serviceWithRealLimiter.login("unknown@example.com", "password123", "203.0.113.1")
        );

        mutableClock.advance(Duration.ofMinutes(16));

        assertThrows(
            InvalidCredentialsException.class,
            () -> serviceWithRealLimiter.login("unknown@example.com", "password123", "203.0.113.1")
        );
    }

    @Test
    void requestPasswordReset_issuesTokenAndSendsEmail_whenAccountExistsAndActive() {
        UUID userId = UUID.randomUUID();
        User user = User.registeredStudent("student@example.com", "hashed-password");
        // User.userId is @GeneratedValue: only real JPA persistence
        // populates it. ReflectionTestUtils sets it directly so this test
        // can assert the *exact* id AuthService passes downstream, instead
        // of a loose any()/isNull() match that would also pass if the
        // production code silently dropped the id somewhere.
        ReflectionTestUtils.setField(user, "userId", userId);
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(user));
        when(passwordResetTokenService.issue(userId)).thenReturn(
            new PasswordResetTokenService.IssuedResetToken(
                "raw-reset-token",
                PasswordResetToken.issue(userId, "hash", NOW, NOW.plusSeconds(1800))
            )
        );

        authService.requestPasswordReset("student@example.com", "127.0.0.1");

        verify(passwordResetTokenService).issue(userId);
        verify(passwordResetMailer).sendPasswordResetEmail("student@example.com", "raw-reset-token");
        verify(auditService).record(
            eq(userId), eq("PASSWORD_RESET_REQUESTED"), eq("USER"), eq(userId), isNull(), eq("127.0.0.1")
        );
    }

    @Test
    void requestPasswordReset_sendsNoEmailAndRecordsNoAudit_whenAccountDoesNotExist() {
        when(userRepository.findByEmail("unknown@example.com")).thenReturn(Optional.empty());

        authService.requestPasswordReset("unknown@example.com", "127.0.0.1");

        verifyNoInteractions(passwordResetMailer, auditService);
    }

    @Test
    void requestPasswordReset_sendsNoEmailAndRecordsNoAudit_whenAccountSuspended() {
        User user = User.registeredStudent("student@example.com", "hashed-password");
        user.setStatus(AccountStatus.SUSPENDED);
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(user));

        authService.requestPasswordReset("student@example.com", "127.0.0.1");

        verifyNoInteractions(passwordResetMailer, auditService);
    }

    @Test
    void requestPasswordReset_allowsRequest_whenWithinRateLimit() {
        when(userRepository.findByEmail("unknown@example.com")).thenReturn(Optional.empty());

        authService.requestPasswordReset("unknown@example.com", "127.0.0.1");

        verify(rateLimiter).tryConsume("password-reset:127.0.0.1");
    }

    @Test
    void requestPasswordReset_throwsRateLimitExceededException_whenLimitExceeded() {
        when(rateLimiter.tryConsume("password-reset:127.0.0.1")).thenReturn(false);

        assertThrows(
            RateLimitExceededException.class,
            () -> authService.requestPasswordReset("student@example.com", "127.0.0.1")
        );

        verifyNoInteractions(passwordResetMailer);
    }

    private static final String EXPECTED_INVALID_RESET_TOKEN_MESSAGE = "password reset token is invalid or expired";

    @Test
    void resetPassword_updatesPasswordAndRevokesSessions_onValidToken() {
        UUID userId = UUID.randomUUID();
        User user = User.registeredStudent("student@example.com", "old-hash");
        PasswordResetToken token = PasswordResetToken.issue(userId, "hash", NOW.minusSeconds(60), NOW.plusSeconds(1000));
        when(passwordResetTokenService.findByRawToken("raw-reset-token")).thenReturn(Optional.of(token));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("newPassword123")).thenReturn("new-hash");

        authService.resetPassword("raw-reset-token", "newPassword123", "127.0.0.1");

        assertEquals("new-hash", user.getPasswordHash());
        verify(userRepository).save(user);
        verify(passwordResetTokenService).markUsed(token);
        verify(passwordResetTokenService).invalidateOutstandingTokens(userId);
        verify(refreshTokenService).revokeAllForUser(userId);
        verify(auditService).record(
            eq(userId), eq("PASSWORD_RESET_COMPLETED"), eq("USER"), eq(userId), isNull(), eq("127.0.0.1")
        );
    }

    @Test
    void resetPassword_throwsInvalidResetTokenException_withFixedSafeMessage_whenTokenNotFound() {
        when(passwordResetTokenService.findByRawToken("bad-token")).thenReturn(Optional.empty());

        InvalidResetTokenException ex = assertThrows(
            InvalidResetTokenException.class,
            () -> authService.resetPassword("bad-token", "newPassword123", "127.0.0.1")
        );

        assertEquals(EXPECTED_INVALID_RESET_TOKEN_MESSAGE, ex.getMessage());
        verifyNoInteractions(refreshTokenService, passwordEncoder);
    }

    @Test
    void resetPassword_throwsInvalidResetTokenException_withFixedSafeMessage_whenTokenExpired() {
        UUID userId = UUID.randomUUID();
        PasswordResetToken expiredToken = PasswordResetToken.issue(
            userId, "hash", NOW.minus(2, ChronoUnit.HOURS), NOW.minus(1, ChronoUnit.HOURS)
        );
        when(passwordResetTokenService.findByRawToken("expired-token")).thenReturn(Optional.of(expiredToken));

        InvalidResetTokenException ex = assertThrows(
            InvalidResetTokenException.class,
            () -> authService.resetPassword("expired-token", "newPassword123", "127.0.0.1")
        );

        assertEquals(EXPECTED_INVALID_RESET_TOKEN_MESSAGE, ex.getMessage());
        verifyNoInteractions(refreshTokenService, passwordEncoder);
    }

    @Test
    void resetPassword_throwsInvalidResetTokenException_whenTokenExpiresAtExactCurrentInstant() {
        // Boundary case: expiresAt == clock.instant() must be rejected, not
        // treated as "not yet expired" (isBefore(now) alone would be false
        // for an equal instant and wrongly allow the token through).
        UUID userId = UUID.randomUUID();
        PasswordResetToken tokenExpiringNow =
            PasswordResetToken.issue(userId, "hash", NOW.minusSeconds(1800), NOW);
        when(passwordResetTokenService.findByRawToken("expiring-now-token")).thenReturn(Optional.of(tokenExpiringNow));

        InvalidResetTokenException ex = assertThrows(
            InvalidResetTokenException.class,
            () -> authService.resetPassword("expiring-now-token", "newPassword123", "127.0.0.1")
        );

        assertEquals(EXPECTED_INVALID_RESET_TOKEN_MESSAGE, ex.getMessage());
        verifyNoInteractions(refreshTokenService, passwordEncoder);
    }

    @Test
    void resetPassword_throwsInvalidResetTokenException_withFixedSafeMessage_whenTokenAlreadyUsed() {
        UUID userId = UUID.randomUUID();
        PasswordResetToken usedToken =
            PasswordResetToken.issue(userId, "hash", NOW.minusSeconds(100), NOW.plusSeconds(1000));
        usedToken.markUsed(NOW.minusSeconds(50));
        when(passwordResetTokenService.findByRawToken("reused-token")).thenReturn(Optional.of(usedToken));

        InvalidResetTokenException ex = assertThrows(
            InvalidResetTokenException.class,
            () -> authService.resetPassword("reused-token", "newPassword123", "127.0.0.1")
        );

        assertEquals(EXPECTED_INVALID_RESET_TOKEN_MESSAGE, ex.getMessage());
        verifyNoInteractions(refreshTokenService, passwordEncoder);
    }

    @Test
    void resetPassword_throwsInvalidResetTokenException_withFixedSafeMessage_whenConcurrentReuseDetected() {
        // Simulates two requests racing to consume the same token:
        // PasswordResetTokenService.markUsed flushes immediately against
        // the entity's @Version column, so the second caller observes this
        // exception instead of silently resetting the password twice.
        UUID userId = UUID.randomUUID();
        User user = User.registeredStudent("student@example.com", "old-hash");
        PasswordResetToken token = PasswordResetToken.issue(userId, "hash", NOW.minusSeconds(60), NOW.plusSeconds(1000));
        when(passwordResetTokenService.findByRawToken("raced-token")).thenReturn(Optional.of(token));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        doThrow(new ObjectOptimisticLockingFailureException(PasswordResetToken.class, "id"))
            .when(passwordResetTokenService).markUsed(token);

        InvalidResetTokenException ex = assertThrows(
            InvalidResetTokenException.class,
            () -> authService.resetPassword("raced-token", "newPassword123", "127.0.0.1")
        );

        assertEquals(EXPECTED_INVALID_RESET_TOKEN_MESSAGE, ex.getMessage());
        // The password must not have been changed, saved, or the user's
        // sessions revoked when consumption itself lost the race.
        assertEquals("old-hash", user.getPasswordHash());
        verifyNoInteractions(passwordEncoder, refreshTokenService);
        verify(userRepository, never()).save(any());
        verify(passwordResetTokenService, never()).invalidateOutstandingTokens(any());
    }

    @Test
    void resetPassword_throwsRateLimitExceededException_whenLimitExceeded() {
        when(rateLimiter.tryConsume("password-reset-confirm:127.0.0.1")).thenReturn(false);

        assertThrows(
            RateLimitExceededException.class,
            () -> authService.resetPassword("some-token", "newPassword123", "127.0.0.1")
        );

        verifyNoInteractions(passwordResetTokenService);
    }

    private static final class MutableClock extends Clock {
        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
