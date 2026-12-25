package com.lean.techgauge.competency;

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
    private final AuditTrail audit;

    CompetencyService(CompetencyRepository repository, AuditTrail audit) {
        this.repository = repository;
        this.audit = audit;
    }

    public PageResponse<CompetencySummaryResponse> list(
            Boolean active, CompetencyCategory category, String search, PageQuery pageQuery) {
        Pageable pageable = pageQuery.toPageable(SORTABLE_FIELDS, DEFAULT_SORT);
        return PageResponse.from(repository.search(active, category, SearchPattern.contains(search), pageable)
                .map(CompetencySummaryResponse::from));
    }

    public CompetencyResponse get(Long id) {
        return CompetencyResponse.from(find(id));
    }

    @Transactional
    public CompetencyResponse create(CreateCompetencyRequest request, Long actorId) {
        String name = request.name().strip();
        if (repository.existsActiveWithName(name)) {
            throw duplicateName(name);
        }
        CompetencyResponse created = save(new Competency(name, normalize(request.description()), request.category(),
                request.evaluationCriteria().strip()));
        audit.record(actorId, AuditAction.COMPETENCY_CREATED, created.id(),
                AuditDetails.create().with("category", request.category()));
        return created;
    }

    @Transactional
    public CompetencyResponse update(Long id, UpdateCompetencyRequest request, Long actorId) {
        Competency competency = findForUpdate(id, request.version());
        String name = request.name().strip();
        if (competency.isActive() && repository.existsOtherActiveWithName(name, id)) {
            throw duplicateName(name);
        }
        String description = normalize(request.description());
        String criteria = request.evaluationCriteria().strip();
        AuditDetails changes = AuditDetails.create()
                .compare("name", competency.getName(), name)
                .compare("description", competency.getDescription(), description)
                .compare("category", competency.getCategory(), request.category())
                .compare("evaluationCriteria", competency.getEvaluationCriteria(), criteria);
        competency.update(name, description, request.category(), criteria);
        CompetencyResponse saved = save(competency);
        if (changes.hasChanges()) {
            audit.record(actorId, AuditAction.COMPETENCY_UPDATED, id, changes);
        }
        return saved;
    }

    @Transactional
    public CompetencyResponse changeStatus(Long id, ChangeStatusRequest request, Long actorId) {
        Competency competency = findForUpdate(id, request.version());
        boolean before = competency.isActive();
        if (request.active() && !competency.isActive()
                && repository.existsOtherActiveWithName(competency.getName(), id)) {
            throw duplicateName(competency.getName());
        }
        competency.setActive(request.active());
        CompetencyResponse saved = save(competency);
        if (before != request.active()) {
            audit.record(actorId, AuditAction.COMPETENCY_STATUS_CHANGED, id,
                    AuditDetails.create().fromTo(before, request.active()));
        }
        return saved;
    }

    private Competency find(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Competency", id));
    }

    /** Rejects edits based on outdated data; changes made after this check are caught by the entity's version. */
    private Competency findForUpdate(Long id, Long expectedVersion) {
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
