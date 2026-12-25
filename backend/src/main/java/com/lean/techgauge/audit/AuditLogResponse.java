package com.lean.techgauge.audit;

import java.time.Instant;
import java.util.Map;

/**
 * One audit entry (AUD N4).
 *
 * @param actor null when the application itself acted, such as the first administrator created at startup
 * @param details IDs, codes and the names of changed fields, never values; null without details
 */
record AuditLogResponse(
        Long id,
        Instant occurredAt,
        AuditActorResponse actor,
        AuditAction action,
        AuditEntity entityType,
        Long entityId,
        String requestId,
        Map<String, Object> details) {
}
