package com.lean.techgauge.audit;

import com.lean.techgauge.common.RequestId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Records audit entries (AUD A1-A4). An entry is written in the transaction of the change it records (A3), so a
 * change that fails or is rolled back leaves none, and a change cannot be saved without its entry: calling outside a
 * transaction is an error.
 */
@Service
public class AuditTrail {

    private final AuditLogRepository repository;
    private final JsonMapper jsonMapper;

    AuditTrail(AuditLogRepository repository, JsonMapper jsonMapper) {
        this.repository = repository;
        this.jsonMapper = jsonMapper;
    }

    /**
     * Records an operation without details.
     *
     * @param actorId the user who did it; null for the application itself, for example at startup
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Long actorId, AuditAction action, Long entityId) {
        save(actorId, action, entityId, null);
    }

    /** Records an operation with its details. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Long actorId, AuditAction action, Long entityId, AuditDetails details) {
        save(actorId, action, entityId, jsonMapper.writeValueAsString(details.toMap()));
    }

    private void save(Long actorId, AuditAction action, Long entityId, String details) {
        repository.save(new AuditLog(actorId, action, entityId, RequestId.current().orElse(null), details));
    }
}
