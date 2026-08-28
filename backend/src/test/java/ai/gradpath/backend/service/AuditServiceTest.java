package ai.gradpath.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;

import ai.gradpath.backend.entity.AuditLog;
import ai.gradpath.backend.repository.AuditLogRepository;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AuditServiceTest {

    @Mock
    private AuditLogRepository auditLogRepository;

    @Test
    void record_savesAuditLogWithGivenFields() {
        AuditService auditService = new AuditService(auditLogRepository);
        UUID actorUserId = UUID.randomUUID();
        UUID entityId = UUID.randomUUID();
        Map<String, Object> metadata = Map.of("reason", "invalid_credentials");

        auditService.record(actorUserId, "LOGIN_FAILED", "USER", entityId, metadata, "127.0.0.1");

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());

        AuditLog saved = captor.getValue();
        assertEquals(actorUserId, saved.getActorUserId());
        assertEquals("LOGIN_FAILED", saved.getAction());
        assertEquals("USER", saved.getEntityType());
        assertEquals(entityId, saved.getEntityId());
        assertEquals("invalid_credentials", saved.getMetadata().get("reason"));
        assertEquals("127.0.0.1", saved.getIpAddress());
    }

    @Test
    void constructor_throwsIllegalStateException_whenRepositoryIsNull() {
        assertThrows(IllegalStateException.class, () -> new AuditService(null));
    }
}
