package com.lean.techgauge.audit;

import com.lean.techgauge.common.PageResponse;
import com.lean.techgauge.common.TechnicalAdminOnly;
import jakarta.validation.Valid;
import java.time.Instant;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The audit log, read only, for technical administrators (AUD N1). Nothing changes or deletes an entry (A9). */
@RestController
@RequestMapping(AuditLogController.PATH)
@TechnicalAdminOnly
class AuditLogController {

    static final String PATH = "/api/v1/audit-logs";

    private final AuditLogService service;

    AuditLogController(AuditLogService service) {
        this.service = service;
    }

    /**
     * Newest first by default. {@code from} (inclusive) and {@code to} (exclusive) filter by the time of the entry, as
     * instants with a time zone offset; {@code entityId} needs {@code entityType}.
     */
    @GetMapping
    public PageResponse<AuditLogResponse> list(
            @RequestParam(required = false) Long actorUserId,
            @RequestParam(required = false) AuditAction action,
            @RequestParam(required = false) AuditEntity entityType,
            @RequestParam(required = false) Long entityId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @Valid @ParameterObject AuditLogPageQuery pageQuery) {
        return service.list(new AuditLogFilter(actorUserId, action, entityType, entityId, from, to), pageQuery);
    }

    @GetMapping("/{id}")
    public AuditLogResponse get(@PathVariable Long id) {
        return service.get(id);
    }
}
