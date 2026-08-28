package ai.gradpath.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "audit_log")
@Immutable
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "audit_id")
    private UUID auditId;

    @Column(name = "actor_user_id", updatable = false)
    private UUID actorUserId;

    @Column(nullable = false, length = 50, updatable = false)
    private String action;

    @Column(name = "entity_type", nullable = false, length = 50, updatable = false)
    private String entityType;

    @Column(name = "entity_id", updatable = false)
    private UUID entityId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", updatable = false)
    private Map<String, Object> metadata;

    @Column(name = "ip_address", length = 45, updatable = false)
    private String ipAddress;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AuditLog() {
    }

    private AuditLog(
        UUID actorUserId,
        String action,
        String entityType,
        UUID entityId,
        Map<String, Object> metadata,
        String ipAddress
    ) {
        this.actorUserId = actorUserId;
        this.action = action;
        this.entityType = entityType;
        this.entityId = entityId;
        this.metadata = (metadata != null) ? copyMutableMap(metadata) : null;
        this.ipAddress = ipAddress;
    }

    public static AuditLog record(
        UUID actorUserId,
        String action,
        String entityType,
        UUID entityId,
        Map<String, Object> metadata,
        String ipAddress
    ) {
        if (action == null || action.isBlank()) {
            throw new IllegalArgumentException("action must not be blank");
        }
        if (entityType == null || entityType.isBlank()) {
            throw new IllegalArgumentException("entityType must not be blank");
        }
        return new AuditLog(actorUserId, action, entityType, entityId, metadata, ipAddress);
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public UUID getAuditId() {
        return auditId;
    }

    public UUID getActorUserId() {
        return actorUserId;
    }

    public String getAction() {
        return action;
    }

    public String getEntityType() {
        return entityType;
    }

    public UUID getEntityId() {
        return entityId;
    }

    public Map<String, Object> getMetadata() {
        return metadata == null ? null : copyUnmodifiableMap(metadata);
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    private static String validatedKey(Object key) {
        if (key == null) {
            throw new IllegalArgumentException("Metadata object key must not be null");
        }
        if (!(key instanceof String)) {
            throw new IllegalArgumentException("Unsupported metadata key type: " + key.getClass().getName());
        }
        return (String) key;
    }

    private static Object copyMutableValue(Object value) {
        if (value == null || value instanceof String || value instanceof Number || value instanceof Boolean) {
            return value;
        }
        if (value instanceof Map<?, ?> map) {
            return copyMutableMap(map);
        }
        if (value instanceof List<?> list) {
            return copyMutableList(list);
        }
        throw new IllegalArgumentException("Unsupported metadata value type: " + value.getClass().getName());
    }

    private static Map<String, Object> copyMutableMap(Map<?, ?> source) {
        Map<String, Object> copy = new HashMap<>();
        for (Map.Entry<?, ?> entry : source.entrySet()) {
            copy.put(validatedKey(entry.getKey()), copyMutableValue(entry.getValue()));
        }
        return copy;
    }

    private static List<Object> copyMutableList(List<?> source) {
        List<Object> copy = new ArrayList<>();
        for (Object element : source) {
            copy.add(copyMutableValue(element));
        }
        return copy;
    }

    private static Object copyUnmodifiableValue(Object value) {
        if (value == null || value instanceof String || value instanceof Number || value instanceof Boolean) {
            return value;
        }
        if (value instanceof Map<?, ?> map) {
            return copyUnmodifiableMap(map);
        }
        if (value instanceof List<?> list) {
            return copyUnmodifiableList(list);
        }
        throw new IllegalArgumentException("Unsupported metadata value type: " + value.getClass().getName());
    }

    private static Map<String, Object> copyUnmodifiableMap(Map<?, ?> source) {
        Map<String, Object> copy = new HashMap<>();
        for (Map.Entry<?, ?> entry : source.entrySet()) {
            copy.put(validatedKey(entry.getKey()), copyUnmodifiableValue(entry.getValue()));
        }
        return Collections.unmodifiableMap(copy);
    }

    private static List<Object> copyUnmodifiableList(List<?> source) {
        List<Object> copy = new ArrayList<>();
        for (Object element : source) {
            copy.add(copyUnmodifiableValue(element));
        }
        return Collections.unmodifiableList(copy);
    }

    @Override
    public String toString() {
        return "AuditLog{auditId=%s, actorUserId=%s, action=%s, entityType=%s, entityId=%s, createdAt=%s}"
            .formatted(auditId, actorUserId, action, entityType, entityId, createdAt);
    }
}
