package ai.gradpath.backend.security;

import ai.gradpath.backend.entity.UserRole;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.io.DecodingException;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.WeakKeyException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    private final SecretKey signingKey;
    private final Duration accessTokenTtl;
    private final Clock clock;

    public JwtService(
        @Value("${app.jwt.secret}") String configuredSecret,
        @Value("${app.jwt.access-token-ttl-seconds:900}") long accessTokenTtlSeconds,
        Clock clock
    ) {
        if (configuredSecret == null || configuredSecret.isBlank()) {
            throw new IllegalStateException("app.jwt.secret (JWT_SECRET) must not be null or blank");
        }
        byte[] decoded;
        try {
            decoded = Decoders.BASE64.decode(configuredSecret);
        } catch (DecodingException e) {
            throw new IllegalStateException(
                "app.jwt.secret (JWT_SECRET) must be valid Base64-encoded key material", e);
        }
        try {
            this.signingKey = Keys.hmacShaKeyFor(decoded);
        } catch (WeakKeyException e) {
            throw new IllegalStateException(
                "app.jwt.secret (JWT_SECRET) decodes to a key shorter than the HS256 minimum (256 bits / 32 bytes)",
                e
            );
        }
        if (accessTokenTtlSeconds <= 0) {
            throw new IllegalStateException("app.jwt.access-token-ttl-seconds must be positive");
        }
        if (clock == null) {
            throw new IllegalStateException("clock must not be null");
        }
        this.accessTokenTtl = Duration.ofSeconds(accessTokenTtlSeconds);
        this.clock = clock;
    }

    public String issueAccessToken(UUID userId, String email, UserRole role) {
        Instant now = clock.instant();
        return Jwts.builder()
            .subject(userId.toString())
            .claim("email", email)
            .claim("role", role.name())
            .issuedAt(Date.from(now))
            .expiration(Date.from(now.plus(accessTokenTtl)))
            .signWith(signingKey)
            .compact();
    }

    public Optional<Claims> parseAndValidate(String token) {
        try {
            Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .clock(() -> Date.from(clock.instant()))
                .build()
                .parseSignedClaims(token)
                .getPayload();
            return Optional.of(claims);
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public Duration getAccessTokenTtl() {
        return accessTokenTtl;
    }
}
