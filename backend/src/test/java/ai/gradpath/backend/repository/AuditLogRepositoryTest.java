package ai.gradpath.backend.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ai.gradpath.backend.entity.AuditLog;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@TestPropertySource(properties = "spring.jpa.hibernate.ddl-auto=validate")
class AuditLogRepositoryTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16.14-alpine");

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void save_populatesCreatedAt_andSupportsNullActorUserId() {
        AuditLog log = auditLogRepository.saveAndFlush(
            AuditLog.record(null, "LOGIN_FAILED", "USER", null, null, "127.0.0.1")
        );
        entityManager.clear();

        AuditLog reloaded = auditLogRepository.findById(log.getAuditId()).orElseThrow();

        assertNotNull(reloaded.getCreatedAt());
        assertNull(reloaded.getActorUserId());
        assertEquals("LOGIN_FAILED", reloaded.getAction());
        assertEquals("USER", reloaded.getEntityType());
        assertEquals("127.0.0.1", reloaded.getIpAddress());
    }

    @Test
    @SuppressWarnings("unchecked")
    void metadata_roundTripsNestedMapsListsAndNullValues_throughJsonb() {
        Map<String, Object> context = new HashMap<>();
        context.put("ip", "10.0.0.1");
        context.put("userAgent", null);

        Map<String, Object> metadata = new HashMap<>();
        metadata.put("reason", "token reuse detected");
        metadata.put("attempts", List.of(1, 2, 3));
        metadata.put("context", context);

        UUID entityId = UUID.randomUUID();
        AuditLog log = auditLogRepository.saveAndFlush(
            AuditLog.record(null, "REFRESH_TOKEN_REUSE_DETECTED", "REFRESH_TOKEN", entityId, metadata, "10.0.0.1")
        );
        entityManager.clear();

        AuditLog reloaded = auditLogRepository.findById(log.getAuditId()).orElseThrow();
        Map<String, Object> reloadedMetadata = reloaded.getMetadata();

        assertEquals("token reuse detected", reloadedMetadata.get("reason"));

        List<?> attempts = (List<?>) reloadedMetadata.get("attempts");
        assertEquals(3, attempts.size());
        assertEquals(1L, ((Number) attempts.get(0)).longValue());
        assertEquals(2L, ((Number) attempts.get(1)).longValue());
        assertEquals(3L, ((Number) attempts.get(2)).longValue());

        Map<?, ?> reloadedContext = (Map<?, ?>) reloadedMetadata.get("context");
        assertEquals("10.0.0.1", reloadedContext.get("ip"));
        assertTrue(reloadedContext.containsKey("userAgent"));
        assertNull(reloadedContext.get("userAgent"));

        assertThrows(UnsupportedOperationException.class, () -> reloadedMetadata.put("new", "value"));
        assertThrows(
            UnsupportedOperationException.class,
            () -> ((Map<String, Object>) reloadedContext).put("new", "value")
        );
        assertThrows(UnsupportedOperationException.class, () -> ((List<Object>) attempts).add(4));
    }

    @Test
    void getMetadata_returnsNull_whenNoMetadataProvided() {
        AuditLog log = auditLogRepository.saveAndFlush(
            AuditLog.record(null, "SOME_ACTION", "SOME_ENTITY", null, null, null)
        );
        entityManager.clear();

        AuditLog reloaded = auditLogRepository.findById(log.getAuditId()).orElseThrow();

        assertNull(reloaded.getMetadata());
        assertNull(reloaded.getIpAddress());
    }
}
