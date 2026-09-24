package ai.gradpath.backend.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ai.gradpath.backend.entity.PasswordResetToken;
import ai.gradpath.backend.entity.User;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@TestPropertySource(properties = "spring.jpa.hibernate.ddl-auto=validate")
class PasswordResetTokenRepositoryTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16.14-alpine");

    @Autowired
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @Autowired
    private TestEntityManager entityManager;

    private User persistUser(String email) {
        return entityManager.persistAndFlush(User.registeredStudent(email, "hash"));
    }

    @Test
    void findByTokenHash_returnsSavedToken() {
        User user = persistUser("token-lookup@example.com");
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        PasswordResetToken token = passwordResetTokenRepository.saveAndFlush(
            PasswordResetToken.issue(user.getUserId(), "hash-lookup", now, now.plus(30, ChronoUnit.MINUTES))
        );

        Optional<PasswordResetToken> found = passwordResetTokenRepository.findByTokenHash("hash-lookup");

        assertTrue(found.isPresent());
        assertEquals(token.getResetTokenId(), found.get().getResetTokenId());
    }

    @Test
    void findByTokenHash_returnsEmpty_whenNoMatch() {
        Optional<PasswordResetToken> found = passwordResetTokenRepository.findByTokenHash("no-such-hash");

        assertTrue(found.isEmpty());
    }

    @Test
    void save_rejectsDuplicateTokenHash() {
        User user = persistUser("dup-hash@example.com");
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        passwordResetTokenRepository.saveAndFlush(
            PasswordResetToken.issue(user.getUserId(), "dup-hash", now, now.plus(30, ChronoUnit.MINUTES))
        );

        PasswordResetToken duplicate =
            PasswordResetToken.issue(user.getUserId(), "dup-hash", now, now.plus(30, ChronoUnit.MINUTES));

        assertThrows(
            DataIntegrityViolationException.class,
            () -> passwordResetTokenRepository.saveAndFlush(duplicate)
        );
    }

    @Test
    void markUsed_persistsUsedAt() {
        User user = persistUser("mark-used@example.com");
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        PasswordResetToken token = passwordResetTokenRepository.saveAndFlush(
            PasswordResetToken.issue(user.getUserId(), "hash-used", now, now.plus(30, ChronoUnit.MINUTES))
        );

        Instant usedAt = now.plusSeconds(5);
        token.markUsed(usedAt);
        passwordResetTokenRepository.saveAndFlush(token);

        PasswordResetToken reloaded = passwordResetTokenRepository.findByTokenHash("hash-used").orElseThrow();
        assertEquals(usedAt, reloaded.getUsedAt());
    }

    @Test
    void markUsed_secondConcurrentWriterFailsWithOptimisticLockException() {
        // Simulates two requests racing to consume the same reset token:
        // each loads its own copy of the row before either writes, mirroring
        // what two concurrent HTTP requests would see. The entity's
        // @Version column must make the second writer's stale update fail,
        // not silently overwrite the first writer's already-committed
        // "used" state.
        User user = persistUser("concurrent-reset@example.com");
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        PasswordResetToken token = passwordResetTokenRepository.saveAndFlush(
            PasswordResetToken.issue(user.getUserId(), "hash-concurrent", now, now.plus(30, ChronoUnit.MINUTES))
        );
        UUID tokenId = token.getResetTokenId();
        entityManager.getEntityManager().clear();

        PasswordResetToken requestACopy = passwordResetTokenRepository.findById(tokenId).orElseThrow();
        entityManager.getEntityManager().clear();
        PasswordResetToken requestBCopy = passwordResetTokenRepository.findById(tokenId).orElseThrow();
        // Detach B too, before A's write: otherwise A's later saveAndFlush
        // (a merge by id) would silently overwrite this SAME managed B
        // instance's state via JPA's identity map, defeating the point of
        // representing two independent, already-loaded concurrent readers.
        entityManager.getEntityManager().clear();

        requestACopy.markUsed(now.plusSeconds(1));
        passwordResetTokenRepository.saveAndFlush(requestACopy);

        requestBCopy.markUsed(now.plusSeconds(2));
        assertThrows(
            ObjectOptimisticLockingFailureException.class,
            () -> passwordResetTokenRepository.saveAndFlush(requestBCopy)
        );
    }

    @Test
    void findByUserIdAndUsedAtIsNull_returnsOnlyOutstandingTokens() {
        User user = persistUser("outstanding-tokens@example.com");
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        PasswordResetToken outstanding = passwordResetTokenRepository.saveAndFlush(
            PasswordResetToken.issue(user.getUserId(), "hash-outstanding", now, now.plus(30, ChronoUnit.MINUTES))
        );
        PasswordResetToken alreadyUsed = passwordResetTokenRepository.saveAndFlush(
            PasswordResetToken.issue(user.getUserId(), "hash-already-used", now, now.plus(30, ChronoUnit.MINUTES))
        );
        alreadyUsed.markUsed(now.plusSeconds(1));
        passwordResetTokenRepository.saveAndFlush(alreadyUsed);

        List<PasswordResetToken> outstandingTokens =
            passwordResetTokenRepository.findByUserIdAndUsedAtIsNull(user.getUserId());

        assertEquals(1, outstandingTokens.size());
        assertEquals(outstanding.getResetTokenId(), outstandingTokens.get(0).getResetTokenId());
    }
}
