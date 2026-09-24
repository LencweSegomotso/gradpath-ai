package ai.gradpath.backend.service;

import ai.gradpath.backend.entity.AccountStatus;
import ai.gradpath.backend.entity.RefreshToken;
import ai.gradpath.backend.entity.User;
import ai.gradpath.backend.entity.UserRole;
import ai.gradpath.backend.exception.DuplicateEmailException;
import ai.gradpath.backend.exception.InvalidCredentialsException;
import ai.gradpath.backend.exception.InvalidOrExpiredTokenException;
import ai.gradpath.backend.exception.RateLimitExceededException;
import ai.gradpath.backend.repository.UserRepository;
import ai.gradpath.backend.security.JwtService;
import ai.gradpath.backend.security.RateLimiter;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final AuditService auditService;
    private final RateLimiter rateLimiter;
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
        if (clock == null) {
            throw new IllegalStateException("clock must not be null");
        }
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.auditService = auditService;
        this.rateLimiter = rateLimiter;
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
