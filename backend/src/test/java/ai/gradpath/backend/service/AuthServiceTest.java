package ai.gradpath.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ai.gradpath.backend.entity.AccountStatus;
import ai.gradpath.backend.entity.RefreshToken;
import ai.gradpath.backend.entity.User;
import ai.gradpath.backend.entity.UserRole;
import ai.gradpath.backend.exception.DuplicateEmailException;
import ai.gradpath.backend.exception.InvalidCredentialsException;
import ai.gradpath.backend.exception.InvalidOrExpiredTokenException;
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
import org.springframework.security.crypto.password.PasswordEncoder;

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

    private Clock clock;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        clock = Clock.fixed(NOW, ZoneOffset.UTC);
        lenient().when(rateLimiter.tryConsume(any())).thenReturn(true);
        authService = new AuthService(
            userRepository, passwordEncoder, jwtService, refreshTokenService, auditService, rateLimiter, clock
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
                null, passwordEncoder, jwtService, refreshTokenService, auditService, rateLimiter, clock
            )
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenPasswordEncoderIsNull() {
        assertThrows(
            IllegalStateException.class,
            () -> new AuthService(
                userRepository, null, jwtService, refreshTokenService, auditService, rateLimiter, clock
            )
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenJwtServiceIsNull() {
        assertThrows(
            IllegalStateException.class,
            () -> new AuthService(
                userRepository, passwordEncoder, null, refreshTokenService, auditService, rateLimiter, clock
            )
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenRefreshTokenServiceIsNull() {
        assertThrows(
            IllegalStateException.class,
            () -> new AuthService(
                userRepository, passwordEncoder, jwtService, null, auditService, rateLimiter, clock
            )
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenAuditServiceIsNull() {
        assertThrows(
            IllegalStateException.class,
            () -> new AuthService(
                userRepository, passwordEncoder, jwtService, refreshTokenService, null, rateLimiter, clock
            )
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenRateLimiterIsNull() {
        assertThrows(
            IllegalStateException.class,
            () -> new AuthService(
                userRepository, passwordEncoder, jwtService, refreshTokenService, auditService, null, clock
            )
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenClockIsNull() {
        assertThrows(
            IllegalStateException.class,
            () -> new AuthService(
                userRepository, passwordEncoder, jwtService, refreshTokenService, auditService, rateLimiter, null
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
            userRepository, passwordEncoder, jwtService, refreshTokenService, auditService, realLimiter, mutableClock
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
