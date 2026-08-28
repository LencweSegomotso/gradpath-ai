package ai.gradpath.backend.service;

import ai.gradpath.backend.entity.RefreshToken;
import ai.gradpath.backend.repository.RefreshTokenRepository;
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

@Service
public class RefreshTokenService {

    private final RefreshTokenRepository refreshTokenRepository;
    private final Clock clock;
    private final Duration refreshTokenTtl;
    private final SecureRandom secureRandom = new SecureRandom();

    public record IssuedToken(String rawToken, RefreshToken entity) {
    }

    public RefreshTokenService(
        RefreshTokenRepository refreshTokenRepository,
        Clock clock,
        @Value("${app.jwt.refresh-token-ttl-days:7}") long refreshTokenTtlDays
    ) {
        if (refreshTokenRepository == null) {
            throw new IllegalStateException("refreshTokenRepository must not be null");
        }
        if (clock == null) {
            throw new IllegalStateException("clock must not be null");
        }
        if (refreshTokenTtlDays <= 0) {
            throw new IllegalStateException("app.jwt.refresh-token-ttl-days must be positive");
        }
        this.refreshTokenRepository = refreshTokenRepository;
        this.clock = clock;
        this.refreshTokenTtl = Duration.ofDays(refreshTokenTtlDays);
    }

    @Transactional
    public IssuedToken issue(UUID userId) {
        String rawToken = generateRawToken();
        String hash = hash(rawToken);
        Instant now = clock.instant();
        RefreshToken entity = RefreshToken.issue(userId, hash, now, now.plus(refreshTokenTtl));
        refreshTokenRepository.save(entity);
        return new IssuedToken(rawToken, entity);
    }

    public Optional<RefreshToken> findByRawToken(String rawToken) {
        return refreshTokenRepository.findByTokenHash(hash(rawToken));
    }

    @Transactional
    public IssuedToken rotate(RefreshToken oldToken) {
        IssuedToken newIssued = issue(oldToken.getUserId());
        oldToken.markRotated(clock.instant(), newIssued.entity().getTokenId());
        refreshTokenRepository.save(oldToken);
        return newIssued;
    }

    @Transactional
    public void revokeAllForUser(UUID userId) {
        Instant now = clock.instant();
        List<RefreshToken> active = refreshTokenRepository.findByUserIdAndRevokedAtIsNull(userId);
        for (RefreshToken token : active) {
            token.revoke(now);
        }
        refreshTokenRepository.saveAll(active);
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
