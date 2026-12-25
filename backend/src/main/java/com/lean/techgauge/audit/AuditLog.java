package com.lean.techgauge.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One audit entry (AUD A1): never changed once written (A9), so the entity is immutable and has no setters. The actor
 * and the entity are referred to by ID only, so that the audit module depends on no other module.
 */
@Entity
@Immutable
@Table(name = "audit_log")
class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Instant occurredAt;

    private Long actorUserId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AuditAction action;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AuditEntity entityType;

    @Column(nullable = false)
    private Long entityId;

    private String requestId;

    /** A JSON object, or null without details. */
    @JdbcTypeCode(SqlTypes.JSON)
    private String details;

    protected AuditLog() {
    }

    AuditLog(Long actorUserId, AuditAction action, Long entityId, String requestId, String details) {
        // As the database stores it
        this.occurredAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        this.actorUserId = actorUserId;
        this.action = action;
        this.entityType = action.entity();
        this.entityId = entityId;
        this.requestId = requestId;
        this.details = details;
    }

    Long getId() {
        return id;
    }

    Instant getOccurredAt() {
        return occurredAt;
    }

    Long getActorUserId() {
        return actorUserId;
    }

    AuditAction getAction() {
        return action;
    }

    AuditEntity getEntityType() {
        return entityType;
    }

    Long getEntityId() {
        return entityId;
    }

    String getRequestId() {
        return requestId;
    }

    String getDetails() {
        return details;
    }
}
