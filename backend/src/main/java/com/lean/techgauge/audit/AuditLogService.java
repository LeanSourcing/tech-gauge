package com.lean.techgauge.audit;

import com.lean.techgauge.common.InvalidFieldException;
import com.lean.techgauge.common.PageResponse;
import com.lean.techgauge.common.ResourceNotFoundException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads the audit log (AUD N1-N8). Reading is not recorded (N7): the entries hold only IDs, codes and the names of
 * changed fields. The entries' records are shown by type and ID, not by name (N6).
 */
@Service
@Transactional(readOnly = true)
class AuditLogService {

    private static final Set<String> SORTABLE_FIELDS = Set.of("occurredAt");
    private static final TypeReference<Map<String, Object>> DETAILS = new TypeReference<>() {
    };

    private final AuditLogRepository repository;
    private final AuditActors actors;
    private final JsonMapper jsonMapper;

    AuditLogService(AuditLogRepository repository, AuditActors actors, JsonMapper jsonMapper) {
        this.repository = repository;
        this.actors = actors;
        this.jsonMapper = jsonMapper;
    }

    PageResponse<AuditLogResponse> list(AuditLogFilter filter, AuditLogPageQuery pageQuery) {
        if (filter.from() != null && filter.to() != null && !filter.from().isBefore(filter.to())) {
            throw new InvalidFieldException("to", "must be after from");
        }
        if (filter.entityId() != null && filter.entityType() == null) {
            throw new InvalidFieldException("entityType", "is required with entityId");
        }
        Page<AuditLog> page = repository.search(filter.actorUserId(), filter.action(), filter.entityType(),
                filter.entityId(), filter.from(), filter.to(),
                pageQuery.toPageQuery().toPageable(SORTABLE_FIELDS, "occurredAt"));
        Map<Long, AuditActor> named = actors.findAll(page.getContent().stream()
                .map(AuditLog::getActorUserId)
                .filter(Objects::nonNull)
                .distinct()
                .toList());
        return PageResponse.from(page.map(entry -> response(entry, named)));
    }

    AuditLogResponse get(Long id) {
        AuditLog entry = repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Audit entry", id));
        List<Long> actorIds = entry.getActorUserId() == null ? List.of() : List.of(entry.getActorUserId());
        return response(entry, actors.findAll(actorIds));
    }

    private AuditLogResponse response(AuditLog entry, Map<Long, AuditActor> named) {
        AuditActor actor = entry.getActorUserId() == null ? null : named.get(entry.getActorUserId());
        return new AuditLogResponse(entry.getId(), entry.getOccurredAt(),
                actor == null ? null : AuditActorResponse.from(actor), entry.getAction(), entry.getEntityType(),
                entry.getEntityId(), entry.getRequestId(),
                entry.getDetails() == null ? null : jsonMapper.readValue(entry.getDetails(), DETAILS));
    }
}
