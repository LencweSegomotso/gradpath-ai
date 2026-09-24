package ai.gradpath.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ai.gradpath.backend.entity.PasswordResetToken;
import ai.gradpath.backend.repository.PasswordResetTokenRepository;
import ai.gradpath.backend.service.PasswordResetTokenService.IssuedResetToken;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PasswordResetTokenServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @Mock
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @Test
    void issue_returnsRawTokenWhoseHashMatchesPersistedEntity() {
        PasswordResetTokenService service =
            new PasswordResetTokenService(passwordResetTokenRepository, Clock.fixed(NOW, ZoneOffset.UTC), 30);
        UUID userId = UUID.randomUUID();

        IssuedResetToken issued = service.issue(userId);

        ArgumentCaptor<PasswordResetToken> captor = ArgumentCaptor.forClass(PasswordResetToken.class);
        verify(passwordResetTokenRepository).save(captor.capture());

        PasswordResetToken saved = captor.getValue();
        assertEquals(userId, saved.getUserId());
        assertEquals(sha256Base64(issued.rawToken()), saved.getTokenHash());
        assertEquals(NOW.plusSeconds(1800), saved.getExpiresAt());
    }

    @Test
    void findByRawToken_returnsEntity_whenHashMatches() {
        PasswordResetTokenService service =
            new PasswordResetTokenService(passwordResetTokenRepository, Clock.fixed(NOW, ZoneOffset.UTC), 30);
        UUID userId = UUID.randomUUID();
        PasswordResetToken entity = PasswordResetToken.issue(userId, sha256Base64("raw-token"), NOW, NOW.plusSeconds(1800));
        when(passwordResetTokenRepository.findByTokenHash(sha256Base64("raw-token"))).thenReturn(Optional.of(entity));

        Optional<PasswordResetToken> found = service.findByRawToken("raw-token");

        assertEquals(entity, found.orElseThrow());
    }

    @Test
    void markUsed_persistsUsedAt_andFlushesImmediately() {
        PasswordResetTokenService service =
            new PasswordResetTokenService(passwordResetTokenRepository, Clock.fixed(NOW, ZoneOffset.UTC), 30);
        UUID userId = UUID.randomUUID();
        PasswordResetToken entity =
            PasswordResetToken.issue(userId, "hash", NOW.minusSeconds(10), NOW.plusSeconds(1000));

        service.markUsed(entity);

        assertEquals(NOW, entity.getUsedAt());
        // saveAndFlush (not save): the write must hit the database
        // synchronously here so a concurrent consumer's @Version conflict
        // surfaces at this call, not later at outer-transaction commit.
        verify(passwordResetTokenRepository).saveAndFlush(entity);
    }

    @Test
    void invalidateOutstandingTokens_marksEveryUnusedTokenForUserAsUsed() {
        PasswordResetTokenService service =
            new PasswordResetTokenService(passwordResetTokenRepository, Clock.fixed(NOW, ZoneOffset.UTC), 30);
        UUID userId = UUID.randomUUID();
        PasswordResetToken tokenA =
            PasswordResetToken.issue(userId, "hash-a", NOW.minusSeconds(100), NOW.plusSeconds(1000));
        PasswordResetToken tokenB =
            PasswordResetToken.issue(userId, "hash-b", NOW.minusSeconds(50), NOW.plusSeconds(1000));
        when(passwordResetTokenRepository.findByUserIdAndUsedAtIsNull(userId)).thenReturn(List.of(tokenA, tokenB));

        service.invalidateOutstandingTokens(userId);

        assertEquals(NOW, tokenA.getUsedAt());
        assertEquals(NOW, tokenB.getUsedAt());
        verify(passwordResetTokenRepository).saveAll(List.of(tokenA, tokenB));
    }

    @Test
    void invalidateOutstandingTokens_doesNothing_whenNoOutstandingTokens() {
        PasswordResetTokenService service =
            new PasswordResetTokenService(passwordResetTokenRepository, Clock.fixed(NOW, ZoneOffset.UTC), 30);
        UUID userId = UUID.randomUUID();
        when(passwordResetTokenRepository.findByUserIdAndUsedAtIsNull(userId)).thenReturn(List.of());

        service.invalidateOutstandingTokens(userId);

        verify(passwordResetTokenRepository).saveAll(List.of());
    }

    @Test
    void constructor_throwsIllegalStateException_whenRepositoryIsNull() {
        assertThrows(
            IllegalStateException.class,
            () -> new PasswordResetTokenService(null, Clock.systemUTC(), 30)
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenClockIsNull() {
        assertThrows(
            IllegalStateException.class,
            () -> new PasswordResetTokenService(passwordResetTokenRepository, null, 30)
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenTokenTtlIsZeroOrNegative() {
        assertThrows(
            IllegalStateException.class,
            () -> new PasswordResetTokenService(passwordResetTokenRepository, Clock.systemUTC(), 0)
        );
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
