package com.lean.techgauge.audit;

import java.time.Instant;

/** The list's filters (AUD N2); {@code from} is inclusive and {@code to} exclusive. */
record AuditLogFilter(
        Long actorUserId,
        AuditAction action,
        AuditEntity entityType,
        Long entityId,
        Instant from,
        Instant to) {
}
