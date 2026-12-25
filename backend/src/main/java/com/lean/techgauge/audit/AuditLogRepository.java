package com.lean.techgauge.audit;

import org.springframework.data.repository.Repository;

/** Append only (AUD A9): entries are saved, never changed or deleted, so no other method is offered. */
interface AuditLogRepository extends Repository<AuditLog, Long> {

    AuditLog save(AuditLog entry);
}
