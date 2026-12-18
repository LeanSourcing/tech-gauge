package com.lean.techgauge.competency;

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

/**
 * Competency names are unique among active competencies, ignoring case, so that a competency whose meaning changed
 * can be replaced by a new one with the same name after the old one is deactivated.
 */
@Service
@Transactional(readOnly = true)
class CompetencyService {

    private static final String DEFAULT_SORT = "name";
    private static final Set<String> SORTABLE_FIELDS = Set.of(DEFAULT_SORT, "category", "createdAt");

    private final CompetencyRepository repository;

    CompetencyService(CompetencyRepository repository) {
        this.repository = repository;
    }

    public PageResponse<CompetencySummaryResponse> list(
            Boolean active, CompetencyCategory category, String search, PageQuery pageQuery) {
        Pageable pageable = pageQuery.toPageable(SORTABLE_FIELDS, DEFAULT_SORT);
        return PageResponse.from(repository.search(active, category, SearchPattern.contains(search), pageable)
                .map(CompetencySummaryResponse::from));
    }

    public CompetencyResponse get(UUID id) {
        return CompetencyResponse.from(find(id));
    }

    @Transactional
    public CompetencyResponse create(CreateCompetencyRequest request) {
        String name = request.name().strip();
        if (repository.existsActiveWithName(name)) {
            throw duplicateName(name);
        }
        return save(new Competency(name, normalize(request.description()), request.category(),
                request.evaluationCriteria().strip()));
    }

    @Transactional
    public CompetencyResponse update(UUID id, UpdateCompetencyRequest request) {
        Competency competency = findForUpdate(id, request.version());
        String name = request.name().strip();
        if (competency.isActive() && repository.existsOtherActiveWithName(name, id)) {
            throw duplicateName(name);
        }
        competency.update(name, normalize(request.description()), request.category(),
                request.evaluationCriteria().strip());
        return save(competency);
    }

    @Transactional
    public CompetencyResponse changeStatus(UUID id, ChangeStatusRequest request) {
        Competency competency = findForUpdate(id, request.version());
        if (request.active() && !competency.isActive()
                && repository.existsOtherActiveWithName(competency.getName(), id)) {
            throw duplicateName(competency.getName());
        }
        competency.setActive(request.active());
        return save(competency);
    }

    private Competency find(UUID id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Competency", id));
    }

    /** Rejects edits based on outdated data; changes made after this check are caught by the entity's version. */
    private Competency findForUpdate(UUID id, Long expectedVersion) {
        Competency competency = find(id);
        if (!competency.getVersion().equals(expectedVersion)) {
            throw ConflictException.staleVersion();
        }
        return competency;
    }

    /** Flushes so that the response contains the new version. */
    private CompetencyResponse save(Competency competency) {
        return CompetencyResponse.from(repository.saveAndFlush(competency));
    }

    private static ConflictException duplicateName(String name) {
        return new ConflictException("An active competency named %s already exists.".formatted(name));
    }

    private static String normalize(String description) {
        return description == null || description.isBlank() ? null : description.strip();
    }
}
