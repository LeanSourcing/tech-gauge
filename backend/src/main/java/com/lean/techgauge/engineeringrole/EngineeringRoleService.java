package com.lean.techgauge.engineeringrole;

import com.lean.techgauge.audit.AuditAction;
import com.lean.techgauge.audit.AuditDetails;
import com.lean.techgauge.audit.AuditTrail;
import com.lean.techgauge.common.ChangeStatusRequest;
import com.lean.techgauge.common.ConflictException;
import com.lean.techgauge.common.InvalidFieldException;
import com.lean.techgauge.common.InvalidFieldException.Violation;
import com.lean.techgauge.common.PageQuery;
import com.lean.techgauge.common.PageResponse;
import com.lean.techgauge.common.ResourceNotFoundException;
import com.lean.techgauge.common.SearchPattern;
import com.lean.techgauge.competency.CompetencyLookup;
import com.lean.techgauge.competency.CompetencyReference;
import com.lean.techgauge.seniority.SeniorityLevelLookup;
import com.lean.techgauge.seniority.SeniorityLevelReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Engineering roles and their weighted competency sets.
 *
 * <p>Rules: names are unique among active roles, ignoring case. New roles start inactive. Weights are whole
 * percentages whose total never exceeds 100 and equals 100 for an active role. Inactive seniority levels and
 * competencies cannot be newly selected, but existing selections remain and are shown with {@code active = false}.
 */
@Service
@Transactional(readOnly = true)
class EngineeringRoleService {

    static final int REQUIRED_TOTAL_WEIGHT = 100;

    private static final String DEFAULT_SORT = "name";
    private static final Set<String> SORTABLE_FIELDS = Set.of(DEFAULT_SORT, "defaultDurationMinutes", "createdAt");

    private final EngineeringRoleRepository repository;
    private final SeniorityLevelLookup seniorityLevels;
    private final CompetencyLookup competencies;
    private final AuditTrail audit;

    EngineeringRoleService(EngineeringRoleRepository repository, SeniorityLevelLookup seniorityLevels,
            CompetencyLookup competencies, AuditTrail audit) {
        this.repository = repository;
        this.seniorityLevels = seniorityLevels;
        this.competencies = competencies;
        this.audit = audit;
    }

    public PageResponse<EngineeringRoleSummaryResponse> list(
            Boolean active, Long seniorityLevelId, String search, PageQuery pageQuery) {
        Page<EngineeringRole> page = repository.search(active, seniorityLevelId, SearchPattern.contains(search),
                pageQuery.toPageable(SORTABLE_FIELDS, DEFAULT_SORT));
        Map<Long, SeniorityLevelReference> levels = seniorityLevels.findAll(
                page.getContent().stream().map(EngineeringRole::getSeniorityLevelId).toList());
        return PageResponse.from(page.map(role -> new EngineeringRoleSummaryResponse(role.getId(), role.getName(),
                role.getDescription(), levels.get(role.getSeniorityLevelId()), role.getDefaultDurationMinutes(),
                role.isActive(), role.getVersion())));
    }

    public EngineeringRoleResponse get(Long id) {
        return toResponse(find(id));
    }

    @Transactional
    public EngineeringRoleResponse create(CreateEngineeringRoleRequest request, Long actorId) {
        requireSelectableLevel(request.seniorityLevelId(), null);
        EngineeringRoleResponse created = save(new EngineeringRole(request.name().strip(),
                normalize(request.description()), request.seniorityLevelId(), request.defaultDurationMinutes()));
        audit.record(actorId, AuditAction.ENGINEERING_ROLE_CREATED, created.id(),
                AuditDetails.create().with("seniorityLevelId", request.seniorityLevelId()));
        return created;
    }

    @Transactional
    public EngineeringRoleResponse update(Long id, UpdateEngineeringRoleRequest request, Long actorId) {
        EngineeringRole role = findForUpdate(id, request.version());
        requireSelectableLevel(request.seniorityLevelId(), role.getSeniorityLevelId());
        String name = request.name().strip();
        if (role.isActive() && repository.existsOtherActiveWithName(name, id)) {
            throw duplicateName(name);
        }
        String description = normalize(request.description());
        AuditDetails changes = AuditDetails.create()
                .compare("name", role.getName(), name)
                .compare("description", role.getDescription(), description)
                .compare("seniorityLevelId", role.getSeniorityLevelId(), request.seniorityLevelId())
                .compare("defaultDurationMinutes", role.getDefaultDurationMinutes(), request.defaultDurationMinutes());
        role.update(name, description, request.seniorityLevelId(), request.defaultDurationMinutes());
        EngineeringRoleResponse saved = save(role);
        if (changes.hasChanges()) {
            audit.record(actorId, AuditAction.ENGINEERING_ROLE_UPDATED, id, changes);
        }
        return saved;
    }

    @Transactional
    public EngineeringRoleResponse changeStatus(Long id, ChangeStatusRequest request, Long actorId) {
        EngineeringRole role = findForUpdate(id, request.version());
        boolean before = role.isActive();
        if (request.active() && !role.isActive()) {
            if (role.totalWeight() != REQUIRED_TOTAL_WEIGHT) {
                throw new ConflictException("A role can be activated only when its competency weights total %d; "
                        .formatted(REQUIRED_TOTAL_WEIGHT) + "they total %d.".formatted(role.totalWeight()));
            }
            if (repository.existsOtherActiveWithName(role.getName(), id)) {
                throw duplicateName(role.getName());
            }
        }
        role.setActive(request.active());
        EngineeringRoleResponse saved = save(role);
        if (before != request.active()) {
            audit.record(actorId, AuditAction.ENGINEERING_ROLE_STATUS_CHANGED, id,
                    AuditDetails.create().fromTo(before, request.active()));
        }
        return saved;
    }

    /** Replaces the whole set. The role's version is checked and incremented, also when only a weight changes. */
    @Transactional
    public EngineeringRoleResponse replaceCompetencies(Long id, ReplaceRoleCompetenciesRequest request,
            Long actorId) {
        EngineeringRole role = findForUpdate(id, request.version());
        List<RoleCompetencyRequest> items = request.competencies();
        validateCompetencies(role, items);
        Map<Long, Settings> before = settings(role.getCompetencies());

        List<RoleCompetency> replacement = new ArrayList<>();
        for (int index = 0; index < items.size(); index++) {
            RoleCompetencyRequest item = items.get(index);
            replacement.add(new RoleCompetency(item.competencyId(), item.weight(), item.mandatory(),
                    item.minimumScore(), item.expectedScore(), index));
        }
        role.replaceCompetencies(replacement);
        EngineeringRoleResponse saved = save(role);
        AuditDetails changes = AuditDetails.create().listChanges(before, settings(replacement));
        if (changes.hasChanges()) {
            audit.record(actorId, AuditAction.ROLE_COMPETENCIES_CHANGED, id, changes);
        }
        return saved;
    }

    /** A competency's settings in a role, in their order, compared but not stored in the audit entry. */
    private record Settings(int weight, boolean mandatory, Integer minimumScore, Integer expectedScore) {
    }

    private static Map<Long, Settings> settings(List<RoleCompetency> items) {
        Map<Long, Settings> settings = new LinkedHashMap<>();
        items.stream()
                .sorted(Comparator.comparingInt(RoleCompetency::getDisplayOrder))
                .forEach(item -> settings.put(item.getCompetencyId(), new Settings(item.getWeight(),
                        item.isMandatory(), item.getMinimumScore(), item.getExpectedScore())));
        return settings;
    }

    private void validateCompetencies(EngineeringRole role, List<RoleCompetencyRequest> items) {
        Set<Long> selected = role.getCompetencies().stream()
                .map(RoleCompetency::getCompetencyId)
                .collect(Collectors.toSet());
        Map<Long, CompetencyReference> found = competencies.findAll(
                items.stream().map(RoleCompetencyRequest::competencyId).toList());
        List<Violation> violations = new ArrayList<>();
        Set<Long> seen = new HashSet<>();

        for (int index = 0; index < items.size(); index++) {
            RoleCompetencyRequest item = items.get(index);
            String prefix = "competencies[%d].".formatted(index);
            CompetencyReference competency = found.get(item.competencyId());
            if (!seen.add(item.competencyId())) {
                violations.add(new Violation(prefix + "competencyId", "is listed more than once"));
            } else if (competency == null) {
                violations.add(new Violation(prefix + "competencyId", "does not refer to an existing competency"));
            } else if (!competency.active() && !selected.contains(item.competencyId())) {
                violations.add(new Violation(prefix + "competencyId", "refers to an inactive competency"));
            }
            if (item.minimumScore() != null && !item.mandatory()) {
                violations.add(new Violation(prefix + "minimumScore", "is allowed only for mandatory competencies"));
            }
            if (item.minimumScore() != null && item.expectedScore() != null
                    && item.expectedScore() < item.minimumScore()) {
                violations.add(new Violation(prefix + "expectedScore", "must not be lower than minimumScore"));
            }
        }

        int total = items.stream().mapToInt(RoleCompetencyRequest::weight).sum();
        if (total > REQUIRED_TOTAL_WEIGHT) {
            violations.add(new Violation("competencies",
                    "weights must not total more than %d; they total %d".formatted(REQUIRED_TOTAL_WEIGHT, total)));
        } else if (role.isActive() && total != REQUIRED_TOTAL_WEIGHT) {
            violations.add(new Violation("competencies",
                    "weights must total %d for an active role; they total %d".formatted(REQUIRED_TOTAL_WEIGHT, total)));
        }
        if (!violations.isEmpty()) {
            throw new InvalidFieldException(violations);
        }
    }

    /** A level can be kept after it was deactivated, but only an active level can be newly selected. */
    private void requireSelectableLevel(Long seniorityLevelId, Long currentSeniorityLevelId) {
        SeniorityLevelReference level = seniorityLevels.find(seniorityLevelId)
                .orElseThrow(() -> new InvalidFieldException(
                        "seniorityLevelId", "does not refer to an existing seniority level"));
        if (!level.active() && !Objects.equals(seniorityLevelId, currentSeniorityLevelId)) {
            throw new InvalidFieldException("seniorityLevelId", "refers to an inactive seniority level");
        }
    }

    private EngineeringRoleResponse toResponse(EngineeringRole role) {
        SeniorityLevelReference level = seniorityLevels.find(role.getSeniorityLevelId())
                .orElseThrow(() -> new IllegalStateException("Missing seniority level " + role.getSeniorityLevelId()));
        List<RoleCompetency> selected = role.getCompetencies();
        Map<Long, CompetencyReference> found = competencies.findAll(
                selected.stream().map(RoleCompetency::getCompetencyId).toList());
        List<RoleCompetencyResponse> items = selected.stream()
                .map(item -> new RoleCompetencyResponse(found.get(item.getCompetencyId()), item.getWeight(),
                        item.isMandatory(), item.getMinimumScore(), item.getExpectedScore()))
                .toList();
        return new EngineeringRoleResponse(role.getId(), role.getName(), role.getDescription(), level,
                role.getDefaultDurationMinutes(), role.isActive(), role.getVersion(), role.totalWeight(), items);
    }

    private EngineeringRole find(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Engineering role", id));
    }

    /** Rejects edits based on outdated data; changes made after this check are caught by the entity's version. */
    private EngineeringRole findForUpdate(Long id, Long expectedVersion) {
        EngineeringRole role = find(id);
        if (!role.getVersion().equals(expectedVersion)) {
            throw ConflictException.staleVersion();
        }
        return role;
    }

    /** Flushes so that the response contains the new version. */
    private EngineeringRoleResponse save(EngineeringRole role) {
        return toResponse(repository.saveAndFlush(role));
    }

    private static ConflictException duplicateName(String name) {
        return new ConflictException("An active engineering role named %s already exists.".formatted(name));
    }

    private static String normalize(String description) {
        return description == null || description.isBlank() ? null : description.strip();
    }
}
