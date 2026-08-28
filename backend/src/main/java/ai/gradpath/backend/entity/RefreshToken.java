package ai.gradpath.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "refresh_token")
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "token_id")
    private UUID tokenId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "token_hash", nullable = false, length = 255)
    private String tokenHash;

    @Column(name = "issued_at", nullable = false)
    private Instant issuedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "replaced_by_token_id")
    private UUID replacedByTokenId;

    protected RefreshToken() {
    }

    private RefreshToken(UUID userId, String tokenHash, Instant issuedAt, Instant expiresAt) {
        this.userId = userId;
        this.tokenHash = tokenHash;
        this.issuedAt = issuedAt;
        this.expiresAt = expiresAt;
    }

    public static RefreshToken issue(UUID userId, String tokenHash, Instant issuedAt, Instant expiresAt) {
        if (userId == null) {
            throw new IllegalArgumentException("userId must not be null");
        }
        if (tokenHash == null || tokenHash.isBlank()) {
            throw new IllegalArgumentException("tokenHash must not be blank");
        }
        if (issuedAt == null) {
            throw new IllegalArgumentException("issuedAt must not be null");
        }
        if (expiresAt == null) {
            throw new IllegalArgumentException("expiresAt must not be null");
        }
        if (!expiresAt.isAfter(issuedAt)) {
            throw new IllegalArgumentException("expiresAt must be strictly after issuedAt");
        }
        return new RefreshToken(userId, tokenHash, issuedAt, expiresAt);
    }

    public void revoke(Instant revokedAt) {
        if (revokedAt == null) {
            throw new IllegalArgumentException("revokedAt must not be null");
        }
        if (revokedAt.isBefore(issuedAt)) {
            throw new IllegalArgumentException("revokedAt must not be before issuedAt");
        }
        if (this.revokedAt != null) {
            throw new IllegalStateException("refresh token is already revoked");
        }
        this.revokedAt = revokedAt;
    }

    public void markRotated(Instant revokedAt, UUID replacedByTokenId) {
        if (revokedAt == null) {
            throw new IllegalArgumentException("revokedAt must not be null");
        }
        if (replacedByTokenId == null) {
            throw new IllegalArgumentException("replacedByTokenId must not be null");
        }
        if (revokedAt.isBefore(issuedAt)) {
            throw new IllegalArgumentException("revokedAt must not be before issuedAt");
        }
        if (this.revokedAt != null) {
            throw new IllegalStateException("refresh token is already revoked");
        }
        if (tokenId != null && tokenId.equals(replacedByTokenId)) {
            throw new IllegalArgumentException("replacedByTokenId must not be the token's own id");
        }
        this.revokedAt = revokedAt;
        this.replacedByTokenId = replacedByTokenId;
    }

    public UUID getTokenId() {
        return tokenId;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public Instant getIssuedAt() {
        return issuedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public UUID getReplacedByTokenId() {
        return replacedByTokenId;
    }

    @Override
    public String toString() {
        return "RefreshToken{tokenId=%s, userId=%s, issuedAt=%s, expiresAt=%s, revokedAt=%s, replacedByTokenId=%s}"
            .formatted(tokenId, userId, issuedAt, expiresAt, revokedAt, replacedByTokenId);
    }
}
