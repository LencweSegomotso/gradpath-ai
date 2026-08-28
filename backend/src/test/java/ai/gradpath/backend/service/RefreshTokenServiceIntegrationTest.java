package ai.gradpath.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import ai.gradpath.backend.config.ClockConfig;
import ai.gradpath.backend.entity.RefreshToken;
import ai.gradpath.backend.entity.User;
import ai.gradpath.backend.repository.RefreshTokenRepository;
import ai.gradpath.backend.service.RefreshTokenService.IssuedToken;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@TestPropertySource(properties = "spring.jpa.hibernate.ddl-auto=validate")
@Import({RefreshTokenService.class, ClockConfig.class})
class RefreshTokenServiceIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16.14-alpine");

    @Autowired
    private RefreshTokenService refreshTokenService;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void rotate_marksOldTokenRotated_withNewTokenId() {
        User user = entityManager.persistAndFlush(
            User.registeredStudent("rotate-integration@example.com", "hash")
        );

        IssuedToken original = refreshTokenService.issue(user.getUserId());
        RefreshToken oldToken = original.entity();
        assertNotNull(oldToken.getTokenId());

        IssuedToken rotated = refreshTokenService.rotate(oldToken);

        assertNotNull(rotated.entity().getTokenId());
        assertEquals(rotated.entity().getTokenId(), oldToken.getReplacedByTokenId());
        assertNotNull(oldToken.getRevokedAt());

        RefreshToken reloaded = refreshTokenRepository.findByTokenHash(oldToken.getTokenHash()).orElseThrow();
        assertEquals(rotated.entity().getTokenId(), reloaded.getReplacedByTokenId());
    }
}
