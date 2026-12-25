package com.lean.techgauge.audit;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Append only (AUD A9): entries are saved and read, never changed or deleted, so no method that changes or deletes
 * one is offered.
 */
interface AuditLogRepository extends Repository<AuditLog, Long> {

    AuditLog save(AuditLog entry);

    Optional<AuditLog> findById(Long id);

    /** Every filter is optional; {@code from} is inclusive and {@code to} exclusive (AUD N2). */
    @Query("""
            select a from AuditLog a
            where (:actorUserId is null or a.actorUserId = :actorUserId)
              and (:action is null or a.action = :action)
              and (:entityType is null or a.entityType = :entityType)
              and (:entityId is null or a.entityId = :entityId)
              and (cast(:from as Instant) is null or a.occurredAt >= :from)
              and (cast(:to as Instant) is null or a.occurredAt < :to)
            """)
    Page<AuditLog> search(
            @Param("actorUserId") Long actorUserId,
            @Param("action") AuditAction action,
            @Param("entityType") AuditEntity entityType,
            @Param("entityId") Long entityId,
            @Param("from") Instant from,
            @Param("to") Instant to,
            Pageable pageable);
}
