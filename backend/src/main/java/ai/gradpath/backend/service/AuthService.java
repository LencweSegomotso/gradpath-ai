package ai.gradpath.backend.service;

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
import ai.gradpath.backend.security.JwtService;
import ai.gradpath.backend.security.RateLimiter;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final String GENERIC_INVALID_RESET_TOKEN_MESSAGE = "password reset token is invalid or expired";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final AuditService auditService;
    private final RateLimiter rateLimiter;
    private final PasswordResetTokenService passwordResetTokenService;
    private final PasswordResetMailer passwordResetMailer;
    private final Clock clock;

    public record RegisteredUser(UUID userId, String email, UserRole role, AccountStatus status) {
    }

    public record AuthResult(
        String accessToken,
        long expiresInSeconds,
        String refreshToken,
        UUID userId,
        String email,
        UserRole role,
        AccountStatus status
    ) {
    }

    public record CurrentUser(UUID userId, String email, UserRole role, AccountStatus status) {
    }

    public AuthService(
        UserRepository userRepository,
        PasswordEncoder passwordEncoder,
        JwtService jwtService,
        RefreshTokenService refreshTokenService,
        AuditService auditService,
        RateLimiter rateLimiter,
        PasswordResetTokenService passwordResetTokenService,
        PasswordResetMailer passwordResetMailer,
        Clock clock
    ) {
        if (userRepository == null) {
            throw new IllegalStateException("userRepository must not be null");
        }
        if (passwordEncoder == null) {
            throw new IllegalStateException("passwordEncoder must not be null");
        }
        if (jwtService == null) {
            throw new IllegalStateException("jwtService must not be null");
        }
        if (refreshTokenService == null) {
            throw new IllegalStateException("refreshTokenService must not be null");
        }
        if (auditService == null) {
            throw new IllegalStateException("auditService must not be null");
        }
        if (rateLimiter == null) {
            throw new IllegalStateException("rateLimiter must not be null");
        }
        if (passwordResetTokenService == null) {
            throw new IllegalStateException("passwordResetTokenService must not be null");
        }
        if (passwordResetMailer == null) {
            throw new IllegalStateException("passwordResetMailer must not be null");
        }
        if (clock == null) {
            throw new IllegalStateException("clock must not be null");
        }
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.auditService = auditService;
        this.rateLimiter = rateLimiter;
        this.passwordResetTokenService = passwordResetTokenService;
        this.passwordResetMailer = passwordResetMailer;
        this.clock = clock;
    }

    public RegisteredUser register(String email, String password, String ipAddress) {
        if (!rateLimiter.tryConsume("register:" + ipAddress)) {
            throw new RateLimitExceededException("too many registration attempts, please try again later");
        }
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("email must not be blank");
        }
        validatePassword(password);

        String normalizedEmail = User.normalizeEmail(email);
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new DuplicateEmailException("email is already registered");
        }

        String passwordHash = passwordEncoder.encode(password);
        User user;
        try {
            user = userRepository.save(User.registeredStudent(normalizedEmail, passwordHash));
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateEmailException("email is already registered");
        }

        auditService.record(user.getUserId(), "REGISTER", "USER", user.getUserId(), null, ipAddress);

        return new RegisteredUser(user.getUserId(), user.getEmail(), user.getRole(), user.getStatus());
    }

    public AuthResult login(String email, String password, String ipAddress) {
        if (!rateLimiter.tryConsume("login:" + ipAddress)) {
            throw new RateLimitExceededException("too many login attempts, please try again later");
        }
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("email must not be blank");
        }
        if (password == null || password.isBlank()) {
            throw new IllegalArgumentException("password must not be blank");
        }

        String normalizedEmail = User.normalizeEmail(email);
        Optional<User> maybeUser = userRepository.findByEmail(normalizedEmail);

        if (maybeUser.isEmpty()) {
            auditService.record(
                null, "LOGIN_FAILED", "USER", null, Map.of("reason", "invalid_credentials"), ipAddress
            );
            throw new InvalidCredentialsException("invalid email or password");
        }

        User user = maybeUser.get();

        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            auditService.record(
                user.getUserId(), "LOGIN_FAILED", "USER", user.getUserId(),
                Map.of("reason", "invalid_credentials"), ipAddress
            );
            throw new InvalidCredentialsException("invalid email or password");
        }

        if (user.getStatus() != AccountStatus.ACTIVE) {
            auditService.record(
                user.getUserId(), "LOGIN_FAILED", "USER", user.getUserId(),
                Map.of("reason", "account_suspended"), ipAddress
            );
            throw new InvalidCredentialsException("invalid email or password");
        }

        return issueAuthResult(user);
    }

    public AuthResult refresh(String rawRefreshToken, String ipAddress) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new IllegalArgumentException("rawRefreshToken must not be blank");
        }

        RefreshToken token = refreshTokenService.findByRawToken(rawRefreshToken)
            .orElseThrow(() -> new InvalidOrExpiredTokenException("refresh token is invalid or expired"));

        if (token.getRevokedAt() != null) {
            refreshTokenService.revokeAllForUser(token.getUserId());
            auditService.record(
                token.getUserId(), "REFRESH_TOKEN_REUSE_DETECTED", "REFRESH_TOKEN", token.getTokenId(),
                null, ipAddress
            );
            throw new InvalidOrExpiredTokenException("refresh token is invalid or expired");
        }

        if (token.getExpiresAt().isBefore(clock.instant())) {
            throw new InvalidOrExpiredTokenException("refresh token is invalid or expired");
        }

        User user = userRepository.findById(token.getUserId())
            .orElseThrow(() -> new InvalidOrExpiredTokenException("refresh token is invalid or expired"));

        if (user.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidOrExpiredTokenException("refresh token is invalid or expired");
        }

        RefreshTokenService.IssuedToken rotated = refreshTokenService.rotate(token);
        String accessToken = jwtService.issueAccessToken(user.getUserId(), user.getEmail(), user.getRole());

        return new AuthResult(
            accessToken,
            jwtService.getAccessTokenTtl().getSeconds(),
            rotated.rawToken(),
            user.getUserId(),
            user.getEmail(),
            user.getRole(),
            user.getStatus()
        );
    }

    public void logout(UUID userId) {
        if (userId == null) {
            throw new IllegalArgumentException("userId must not be null");
        }
        refreshTokenService.revokeAllForUser(userId);
    }

    public CurrentUser me(UUID userId) {
        if (userId == null) {
            throw new IllegalArgumentException("userId must not be null");
        }
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new InvalidCredentialsException("authenticated user no longer exists"));
        return new CurrentUser(user.getUserId(), user.getEmail(), user.getRole(), user.getStatus());
    }

    public void requestPasswordReset(String email, String ipAddress) {
        if (!rateLimiter.tryConsume("password-reset:" + ipAddress)) {
            throw new RateLimitExceededException("too many password reset attempts, please try again later");
        }
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("email must not be blank");
        }

        String normalizedEmail = User.normalizeEmail(email);
        Optional<User> maybeUser = userRepository.findByEmail(normalizedEmail);

        // No email or audit record when the account does not exist or is
        // suspended, so this method's caller can always return the same
        // fixed RESPONSE BODY regardless of outcome. This does not make the
        // two branches indistinguishable in general: the active-account
        // branch does strictly more work (token generation and hashing,
        // a mailer call, an audit write), so a sufficiently precise timing
        // measurement could still distinguish "account exists" from
        // "account doesn't exist" here. No constant-time/timing-safe
        // behavior is implemented or claimed.
        if (maybeUser.isPresent() && maybeUser.get().getStatus() == AccountStatus.ACTIVE) {
            User user = maybeUser.get();
            PasswordResetTokenService.IssuedResetToken issued = passwordResetTokenService.issue(user.getUserId());
            passwordResetMailer.sendPasswordResetEmail(user.getEmail(), issued.rawToken());
            auditService.record(user.getUserId(), "PASSWORD_RESET_REQUESTED", "USER", user.getUserId(), null, ipAddress);
        }
    }

    /**
     * Atomic (see {@code @Transactional}): the password update, token
     * consumption, invalidation of the user's other outstanding reset
     * tokens, and refresh-token revocation either all commit together or
     * none do. Concurrent reuse of the same token is rejected, not merely
     * raced: {@link PasswordResetTokenService#markUsed} flushes its update
     * immediately against the token's {@code @Version} column, so a second
     * concurrent call on the same row fails with {@link
     * ObjectOptimisticLockingFailureException} here rather than silently
     * consuming the token twice.
     *
     * <p>Revoking refresh tokens does not invalidate any access JWT already
     * issued before the reset — access tokens are short-lived and
     * stateless, so one issued moments earlier stays valid until it
     * naturally expires ({@code app.jwt.access-token-ttl-seconds}).
     */
    @Transactional
    public void resetPassword(String rawToken, String newPassword, String ipAddress) {
        if (!rateLimiter.tryConsume("password-reset-confirm:" + ipAddress)) {
            throw new RateLimitExceededException("too many password reset attempts, please try again later");
        }
        if (rawToken == null || rawToken.isBlank()) {
            throw new IllegalArgumentException("token must not be blank");
        }
        validatePassword(newPassword);

        PasswordResetToken token = passwordResetTokenService.findByRawToken(rawToken)
            .orElseThrow(() -> new InvalidResetTokenException(GENERIC_INVALID_RESET_TOKEN_MESSAGE));

        // isAfter (not isBefore): a token must be rejected at the exact
        // expiry instant, not only strictly after it.
        if (token.getUsedAt() != null || !token.getExpiresAt().isAfter(clock.instant())) {
            throw new InvalidResetTokenException(GENERIC_INVALID_RESET_TOKEN_MESSAGE);
        }

        User user = userRepository.findById(token.getUserId())
            .orElseThrow(() -> new InvalidResetTokenException(GENERIC_INVALID_RESET_TOKEN_MESSAGE));

        try {
            passwordResetTokenService.markUsed(token);
        } catch (ObjectOptimisticLockingFailureException e) {
            // Another request already consumed this exact token between
            // our read above and this write; treat it identically to an
            // already-used token rather than resetting the password twice.
            throw new InvalidResetTokenException(GENERIC_INVALID_RESET_TOKEN_MESSAGE);
        }

        user.changePasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        passwordResetTokenService.invalidateOutstandingTokens(token.getUserId());
        refreshTokenService.revokeAllForUser(token.getUserId());

        auditService.record(token.getUserId(), "PASSWORD_RESET_COMPLETED", "USER", token.getUserId(), null, ipAddress);
    }

    private AuthResult issueAuthResult(User user) {
        String accessToken = jwtService.issueAccessToken(user.getUserId(), user.getEmail(), user.getRole());
        RefreshTokenService.IssuedToken issuedRefreshToken = refreshTokenService.issue(user.getUserId());
        return new AuthResult(
            accessToken,
            jwtService.getAccessTokenTtl().getSeconds(),
            issuedRefreshToken.rawToken(),
            user.getUserId(),
            user.getEmail(),
            user.getRole(),
            user.getStatus()
        );
    }

    private void validatePassword(String password) {
        if (password == null || password.isBlank()) {
            throw new IllegalArgumentException("password must not be blank");
        }
        if (password.length() < 8 || password.length() > 64) {
            throw new IllegalArgumentException("password must be between 8 and 64 characters");
        }
    }
}
