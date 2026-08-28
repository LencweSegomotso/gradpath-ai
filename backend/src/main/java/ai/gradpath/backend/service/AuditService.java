package ai.gradpath.backend.service;

import ai.gradpath.backend.entity.AuditLog;
import ai.gradpath.backend.repository.AuditLogRepository;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        if (auditLogRepository == null) {
            throw new IllegalStateException("auditLogRepository must not be null");
        }
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(
        UUID actorUserId,
        String action,
        String entityType,
        UUID entityId,
        Map<String, Object> metadata,
        String ipAddress
    ) {
        auditLogRepository.save(AuditLog.record(actorUserId, action, entityType, entityId, metadata, ipAddress));
    }
}
