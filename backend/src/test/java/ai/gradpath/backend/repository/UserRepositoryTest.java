package ai.gradpath.backend.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ai.gradpath.backend.entity.User;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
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
class UserRepositoryTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16.14-alpine");

    @Autowired
    private UserRepository userRepository;

    @Test
    void findByEmail_returnsSavedUser() {
        User user = userRepository.saveAndFlush(User.registeredStudent("student@example.com", "hash"));

        Optional<User> found = userRepository.findByEmail("student@example.com");

        assertTrue(found.isPresent());
        assertEquals(user.getUserId(), found.get().getUserId());
    }

    @Test
    void findByEmail_matchesRegardlessOfOriginalCasing() {
        userRepository.saveAndFlush(User.registeredStudent("Student@Example.com", "hash"));

        Optional<User> found = userRepository.findByEmail("student@example.com");

        assertTrue(found.isPresent());
    }

    @Test
    void findByEmail_returnsEmpty_whenNoMatch() {
        Optional<User> found = userRepository.findByEmail("nobody@example.com");

        assertTrue(found.isEmpty());
    }

    @Test
    void existsByEmail_returnsTrue_whenUserSaved() {
        userRepository.saveAndFlush(User.registeredStudent("exists@example.com", "hash"));

        assertTrue(userRepository.existsByEmail("exists@example.com"));
    }

    @Test
    void existsByEmail_returnsFalse_whenNoMatch() {
        assertFalse(userRepository.existsByEmail("nobody@example.com"));
    }

    @Test
    void save_rejectsDuplicateNormalizedEmail() {
        userRepository.saveAndFlush(User.registeredStudent("dup@example.com", "hash-one"));

        User duplicate = User.registeredStudent("DUP@Example.com", "hash-two");

        assertThrows(
            DataIntegrityViolationException.class,
            () -> userRepository.saveAndFlush(duplicate)
        );
    }
}
