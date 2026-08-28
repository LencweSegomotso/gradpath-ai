package ai.gradpath.backend.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ai.gradpath.backend.entity.RefreshToken;
import ai.gradpath.backend.entity.User;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@TestPropertySource(properties = "spring.jpa.hibernate.ddl-auto=validate")
class RefreshTokenRepositoryTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16.14-alpine");

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private TestEntityManager entityManager;

    private User persistUser(String email) {
        return entityManager.persistAndFlush(User.registeredStudent(email, "hash"));
    }

    @Test
    void findByTokenHash_returnsSavedToken() {
        User user = persistUser("token-lookup@example.com");
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        RefreshToken token = refreshTokenRepository.saveAndFlush(
            RefreshToken.issue(user.getUserId(), "hash-lookup", now, now.plus(7, ChronoUnit.DAYS))
        );

        Optional<RefreshToken> found = refreshTokenRepository.findByTokenHash("hash-lookup");

        assertTrue(found.isPresent());
        assertEquals(token.getTokenId(), found.get().getTokenId());
    }

    @Test
    void findByTokenHash_returnsEmpty_whenNoMatch() {
        Optional<RefreshToken> found = refreshTokenRepository.findByTokenHash("no-such-hash");

        assertTrue(found.isEmpty());
    }

    @Test
    void findByUserIdAndRevokedAtIsNull_returnsOnlyActiveTokens() {
        User user = persistUser("active-tokens@example.com");
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        RefreshToken active = refreshTokenRepository.saveAndFlush(
            RefreshToken.issue(user.getUserId(), "hash-active", now, now.plus(7, ChronoUnit.DAYS))
        );
        RefreshToken toRevoke = refreshTokenRepository.saveAndFlush(
            RefreshToken.issue(user.getUserId(), "hash-revoked", now, now.plus(7, ChronoUnit.DAYS))
        );
        toRevoke.revoke(now.plusSeconds(1));
        refreshTokenRepository.saveAndFlush(toRevoke);

        List<RefreshToken> activeTokens = refreshTokenRepository.findByUserIdAndRevokedAtIsNull(user.getUserId());

        assertEquals(1, activeTokens.size());
        assertEquals(active.getTokenId(), activeTokens.get(0).getTokenId());
    }

    @Test
    void save_rejectsDuplicateTokenHash() {
        User user = persistUser("dup-hash@example.com");
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        refreshTokenRepository.saveAndFlush(
            RefreshToken.issue(user.getUserId(), "dup-hash", now, now.plus(7, ChronoUnit.DAYS))
        );

        RefreshToken duplicate = RefreshToken.issue(user.getUserId(), "dup-hash", now, now.plus(7, ChronoUnit.DAYS));

        assertThrows(
            DataIntegrityViolationException.class,
            () -> refreshTokenRepository.saveAndFlush(duplicate)
        );
    }

    @Test
    void markRotated_persistsReplacedByTokenId() {
        User user = persistUser("rotation@example.com");
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        RefreshToken oldToken = refreshTokenRepository.saveAndFlush(
            RefreshToken.issue(user.getUserId(), "hash-old", now, now.plus(7, ChronoUnit.DAYS))
        );
        RefreshToken newToken = refreshTokenRepository.saveAndFlush(
            RefreshToken.issue(user.getUserId(), "hash-new", now, now.plus(7, ChronoUnit.DAYS))
        );

        Instant revokedAt = now.plusSeconds(1);
        oldToken.markRotated(revokedAt, newToken.getTokenId());
        refreshTokenRepository.saveAndFlush(oldToken);

        RefreshToken reloaded = refreshTokenRepository.findByTokenHash("hash-old").orElseThrow();
        assertEquals(newToken.getTokenId(), reloaded.getReplacedByTokenId());
        assertEquals(revokedAt, reloaded.getRevokedAt());
    }
}
