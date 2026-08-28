package ai.gradpath.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ai.gradpath.backend.entity.RefreshToken;
import ai.gradpath.backend.repository.RefreshTokenRepository;
import ai.gradpath.backend.service.RefreshTokenService.IssuedToken;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Test
    void issue_returnsRawTokenWhoseHashMatchesPersistedEntity() {
        RefreshTokenService service = new RefreshTokenService(refreshTokenRepository, Clock.systemUTC(), 7);
        UUID userId = UUID.randomUUID();

        IssuedToken issued = service.issue(userId);

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(captor.capture());

        RefreshToken saved = captor.getValue();
        assertEquals(userId, saved.getUserId());
        assertEquals(sha256Base64(issued.rawToken()), saved.getTokenHash());
    }

    @Test
    void revokeAllForUser_revokesEveryActiveToken() {
        RefreshTokenService service = new RefreshTokenService(refreshTokenRepository, Clock.systemUTC(), 7);
        UUID userId = UUID.randomUUID();
        Instant now = Instant.now();
        RefreshToken tokenA = RefreshToken.issue(userId, "hash-a", now.minusSeconds(100), now.plusSeconds(1000));
        RefreshToken tokenB = RefreshToken.issue(userId, "hash-b", now.minusSeconds(50), now.plusSeconds(1000));
        when(refreshTokenRepository.findByUserIdAndRevokedAtIsNull(userId)).thenReturn(List.of(tokenA, tokenB));

        service.revokeAllForUser(userId);

        assertNotNull(tokenA.getRevokedAt());
        assertNotNull(tokenB.getRevokedAt());
        verify(refreshTokenRepository).saveAll(List.of(tokenA, tokenB));
    }

    @Test
    void revokeAllForUser_doesNothing_whenNoActiveTokens() {
        RefreshTokenService service = new RefreshTokenService(refreshTokenRepository, Clock.systemUTC(), 7);
        UUID userId = UUID.randomUUID();
        when(refreshTokenRepository.findByUserIdAndRevokedAtIsNull(userId)).thenReturn(List.of());

        service.revokeAllForUser(userId);

        verify(refreshTokenRepository).saveAll(List.of());
    }

    @Test
    void constructor_throwsIllegalStateException_whenRepositoryIsNull() {
        assertThrows(IllegalStateException.class, () -> new RefreshTokenService(null, Clock.systemUTC(), 7));
    }

    @Test
    void constructor_throwsIllegalStateException_whenClockIsNull() {
        assertThrows(
            IllegalStateException.class,
            () -> new RefreshTokenService(refreshTokenRepository, null, 7)
        );
    }

    @Test
    void constructor_throwsIllegalStateException_whenRefreshTokenTtlIsZeroOrNegative() {
        assertThrows(
            IllegalStateException.class,
            () -> new RefreshTokenService(refreshTokenRepository, Clock.systemUTC(), 0)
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
