package ai.gradpath.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

/**
 * {@code version} is an optimistic-locking column (Flyway {@code V4}):
 * {@link ai.gradpath.backend.service.PasswordResetTokenService#markUsed}
 * flushes its save immediately, so a second concurrent consumption attempt
 * on the same row fails fast with
 * {@link org.springframework.orm.ObjectOptimisticLockingFailureException}
 * instead of silently succeeding twice.
 */
@Entity
@Table(name = "password_reset_token")
public class PasswordResetToken {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "reset_token_id")
    private UUID resetTokenId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "token_hash", nullable = false, length = 255)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "used_at")
    private Instant usedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected PasswordResetToken() {
    }

    private PasswordResetToken(UUID userId, String tokenHash, Instant createdAt, Instant expiresAt) {
        this.userId = userId;
        this.tokenHash = tokenHash;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    public static PasswordResetToken issue(UUID userId, String tokenHash, Instant createdAt, Instant expiresAt) {
        if (userId == null) {
            throw new IllegalArgumentException("userId must not be null");
        }
        if (tokenHash == null || tokenHash.isBlank()) {
            throw new IllegalArgumentException("tokenHash must not be blank");
        }
        if (createdAt == null) {
            throw new IllegalArgumentException("createdAt must not be null");
        }
        if (expiresAt == null) {
            throw new IllegalArgumentException("expiresAt must not be null");
        }
        if (!expiresAt.isAfter(createdAt)) {
            throw new IllegalArgumentException("expiresAt must be strictly after createdAt");
        }
        return new PasswordResetToken(userId, tokenHash, createdAt, expiresAt);
    }

    public void markUsed(Instant usedAt) {
        if (usedAt == null) {
            throw new IllegalArgumentException("usedAt must not be null");
        }
        if (usedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("usedAt must not be before createdAt");
        }
        if (this.usedAt != null) {
            throw new IllegalStateException("password reset token has already been used");
        }
        this.usedAt = usedAt;
    }

    public UUID getResetTokenId() {
        return resetTokenId;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getUsedAt() {
        return usedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public long getVersion() {
        return version;
    }

    @Override
    public String toString() {
        return "PasswordResetToken{resetTokenId=%s, userId=%s, createdAt=%s, expiresAt=%s, usedAt=%s}"
            .formatted(resetTokenId, userId, createdAt, expiresAt, usedAt);
    }
}
