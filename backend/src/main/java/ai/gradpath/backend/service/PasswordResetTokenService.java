package ai.gradpath.backend.service;

import ai.gradpath.backend.entity.PasswordResetToken;
import ai.gradpath.backend.repository.PasswordResetTokenRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Issues and consumes single-use password-reset tokens. Only a SHA-256 hash
 * of the raw token is ever persisted (mirrors {@link RefreshTokenService});
 * the raw value is returned once, to the caller, for delivery by
 * {@link PasswordResetMailer}, and must never be logged.
 */
@Service
public class PasswordResetTokenService {

    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final Clock clock;
    private final Duration tokenTtl;
    private final SecureRandom secureRandom = new SecureRandom();

    public record IssuedResetToken(String rawToken, PasswordResetToken entity) {
    }

    public PasswordResetTokenService(
        PasswordResetTokenRepository passwordResetTokenRepository,
        Clock clock,
        @Value("${app.jwt.password-reset-token-ttl-minutes:30}") long tokenTtlMinutes
    ) {
        if (passwordResetTokenRepository == null) {
            throw new IllegalStateException("passwordResetTokenRepository must not be null");
        }
        if (clock == null) {
            throw new IllegalStateException("clock must not be null");
        }
        if (tokenTtlMinutes <= 0) {
            throw new IllegalStateException("app.jwt.password-reset-token-ttl-minutes must be positive");
        }
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.clock = clock;
        this.tokenTtl = Duration.ofMinutes(tokenTtlMinutes);
    }

    @Transactional
    public IssuedResetToken issue(UUID userId) {
        String rawToken = generateRawToken();
        String hash = hash(rawToken);
        Instant now = clock.instant();
        PasswordResetToken entity = PasswordResetToken.issue(userId, hash, now, now.plus(tokenTtl));
        passwordResetTokenRepository.save(entity);
        return new IssuedResetToken(rawToken, entity);
    }

    public Optional<PasswordResetToken> findByRawToken(String rawToken) {
        return passwordResetTokenRepository.findByTokenHash(hash(rawToken));
    }

    /**
     * Marks the token used and flushes immediately, rather than leaving the
     * write to the transaction's eventual commit. Combined with the
     * entity's {@code @Version} column, this makes the update happen
     * synchronously here: if another concurrent request already consumed
     * (and thus already incremented the version of) the same row, this
     * throws {@link org.springframework.orm.ObjectOptimisticLockingFailureException}
     * at this call site — not later, unpredictably, at outer transaction
     * commit — so the caller can catch it and reject the second request.
     */
    @Transactional
    public void markUsed(PasswordResetToken token) {
        token.markUsed(clock.instant());
        passwordResetTokenRepository.saveAndFlush(token);
    }

    /**
     * Marks every other outstanding (unused) token for this user as used,
     * so a successful reset invalidates any other still-live reset links
     * previously issued to the same account. Mirrors
     * {@link RefreshTokenService#revokeAllForUser}.
     */
    @Transactional
    public void invalidateOutstandingTokens(UUID userId) {
        Instant now = clock.instant();
        List<PasswordResetToken> outstanding = passwordResetTokenRepository.findByUserIdAndUsedAtIsNull(userId);
        for (PasswordResetToken token : outstanding) {
            token.markUsed(now);
        }
        passwordResetTokenRepository.saveAll(outstanding);
    }

    private String generateRawToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hash(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hashed);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 must be available", e);
        }
    }
}
