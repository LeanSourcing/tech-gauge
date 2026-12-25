package com.lean.techgauge.seniority;

import com.lean.techgauge.audit.AuditAction;
import com.lean.techgauge.audit.AuditDetails;
import com.lean.techgauge.audit.AuditTrail;
import com.lean.techgauge.common.ChangeStatusRequest;
import com.lean.techgauge.common.ConflictException;
import com.lean.techgauge.common.PageQuery;
import com.lean.techgauge.common.PageResponse;
import com.lean.techgauge.common.ResourceNotFoundException;
import com.lean.techgauge.common.SearchPattern;
import java.util.Set;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class SeniorityLevelService {

    private static final String DEFAULT_SORT = "displayOrder";
    private static final Set<String> SORTABLE_FIELDS = Set.of(DEFAULT_SORT, "code", "name", "createdAt");

    private final SeniorityLevelRepository repository;
    private final AuditTrail audit;

    SeniorityLevelService(SeniorityLevelRepository repository, AuditTrail audit) {
        this.repository = repository;
        this.audit = audit;
    }

    public PageResponse<SeniorityLevelResponse> list(Boolean active, String search, PageQuery pageQuery) {
        Pageable pageable = pageQuery.toPageable(SORTABLE_FIELDS, DEFAULT_SORT);
        return PageResponse.from(repository.search(active, SearchPattern.contains(search), pageable)
                .map(SeniorityLevelResponse::from));
    }

    public SeniorityLevelResponse get(Long id) {
        return SeniorityLevelResponse.from(find(id));
    }

    @Transactional
    public SeniorityLevelResponse create(CreateSeniorityLevelRequest request, Long actorId) {
        if (repository.existsByCode(request.code())) {
            throw new ConflictException("A seniority level with code %s already exists.".formatted(request.code()));
        }
        SeniorityLevelResponse created = save(new SeniorityLevel(request.code(), request.name().strip(),
                normalize(request.description()), request.displayOrder()));
        audit.record(actorId, AuditAction.SENIORITY_LEVEL_CREATED, created.id(),
                AuditDetails.create().with("code", created.code()));
        return created;
    }

    @Transactional
    public SeniorityLevelResponse update(Long id, UpdateSeniorityLevelRequest request, Long actorId) {
        SeniorityLevel level = findForUpdate(id, request.version());
        String name = request.name().strip();
        String description = normalize(request.description());
        AuditDetails changes = AuditDetails.create()
                .compare("name", level.getName(), name)
                .compare("description", level.getDescription(), description)
                .compare("displayOrder", level.getDisplayOrder(), request.displayOrder());
        level.update(name, description, request.displayOrder());
        SeniorityLevelResponse saved = save(level);
        if (changes.hasChanges()) {
            audit.record(actorId, AuditAction.SENIORITY_LEVEL_UPDATED, id, changes);
        }
        return saved;
    }

    @Transactional
    public SeniorityLevelResponse changeStatus(Long id, ChangeStatusRequest request, Long actorId) {
        SeniorityLevel level = findForUpdate(id, request.version());
        boolean before = level.isActive();
        level.setActive(request.active());
        SeniorityLevelResponse saved = save(level);
        if (before != request.active()) {
            audit.record(actorId, AuditAction.SENIORITY_LEVEL_STATUS_CHANGED, id,
                    AuditDetails.create().fromTo(before, request.active()));
        }
        return saved;
    }

    private SeniorityLevel find(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Seniority level", id));
    }

    /** Rejects edits based on outdated data; changes made after this check are caught by the entity's version. */
    private SeniorityLevel findForUpdate(Long id, Long expectedVersion) {
        SeniorityLevel level = find(id);
        if (!level.getVersion().equals(expectedVersion)) {
            throw ConflictException.staleVersion();
        }
        return level;
    }

    /** Flushes so that the response contains the new version. */
    private SeniorityLevelResponse save(SeniorityLevel level) {
        return SeniorityLevelResponse.from(repository.saveAndFlush(level));
    }

    private static String normalize(String description) {
        return description == null || description.isBlank() ? null : description.strip();
    }
}
