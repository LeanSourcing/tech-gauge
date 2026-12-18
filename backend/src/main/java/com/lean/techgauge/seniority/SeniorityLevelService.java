package com.lean.techgauge.seniority;

import com.lean.techgauge.common.ChangeStatusRequest;
import com.lean.techgauge.common.ConflictException;
import com.lean.techgauge.common.PageQuery;
import com.lean.techgauge.common.PageResponse;
import com.lean.techgauge.common.ResourceNotFoundException;
import com.lean.techgauge.common.SearchPattern;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class SeniorityLevelService {

    private static final String DEFAULT_SORT = "displayOrder";
    private static final Set<String> SORTABLE_FIELDS = Set.of(DEFAULT_SORT, "code", "name", "createdAt");

    private final SeniorityLevelRepository repository;

    SeniorityLevelService(SeniorityLevelRepository repository) {
        this.repository = repository;
    }

    public PageResponse<SeniorityLevelResponse> list(Boolean active, String search, PageQuery pageQuery) {
        Pageable pageable = pageQuery.toPageable(SORTABLE_FIELDS, DEFAULT_SORT);
        return PageResponse.from(repository.search(active, SearchPattern.contains(search), pageable)
                .map(SeniorityLevelResponse::from));
    }

    public SeniorityLevelResponse get(UUID id) {
        return SeniorityLevelResponse.from(find(id));
    }

    @Transactional
    public SeniorityLevelResponse create(CreateSeniorityLevelRequest request) {
        if (repository.existsByCode(request.code())) {
            throw new ConflictException("A seniority level with code %s already exists.".formatted(request.code()));
        }
        return save(new SeniorityLevel(request.code(), request.name().strip(),
                normalize(request.description()), request.displayOrder()));
    }

    @Transactional
    public SeniorityLevelResponse update(UUID id, UpdateSeniorityLevelRequest request) {
        SeniorityLevel level = findForUpdate(id, request.version());
        level.update(request.name().strip(), normalize(request.description()), request.displayOrder());
        return save(level);
    }

    @Transactional
    public SeniorityLevelResponse changeStatus(UUID id, ChangeStatusRequest request) {
        SeniorityLevel level = findForUpdate(id, request.version());
        level.setActive(request.active());
        return save(level);
    }

    private SeniorityLevel find(UUID id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Seniority level", id));
    }

    /** Rejects edits based on outdated data; changes made after this check are caught by the entity's version. */
    private SeniorityLevel findForUpdate(UUID id, Long expectedVersion) {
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
