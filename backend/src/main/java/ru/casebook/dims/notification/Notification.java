package ru.casebook.dims.notification;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import ru.casebook.dims.domain.EntityId;

import java.time.Instant;
import java.util.Map;

@Entity
@DynamicUpdate
@Table(name = "notifications")
class Notification extends EntityId {
    private long userId;
    private String type;
    private String objectType;
    private long objectId;
    private Long caseId;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, String> payload;
    private Instant createdAt;
    private Instant readAt;
    private Instant deliveredAt;

    protected Notification() {}

    Notification(long userId, String type, String objectType, long objectId, Long caseId, String message, Instant now) {
        this.userId = userId;
        this.type = type;
        this.objectType = objectType;
        this.objectId = objectId;
        this.caseId = caseId;
        this.payload = Map.of("message", message);
        this.createdAt = now;
    }

    NotificationService.Item deliver(Instant now) {
        if (deliveredAt == null) deliveredAt = now;
        return new NotificationService.Item(id(), type, objectType, objectId, caseId, payload.get("message"), createdAt, readAt);
    }
}
