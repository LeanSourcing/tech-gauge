package com.lean.techgauge.engineeringrole;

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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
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

    EngineeringRoleService(
            EngineeringRoleRepository repository, SeniorityLevelLookup seniorityLevels, CompetencyLookup competencies) {
        this.repository = repository;
        this.seniorityLevels = seniorityLevels;
        this.competencies = competencies;
    }

    public PageResponse<EngineeringRoleSummaryResponse> list(
            Boolean active, UUID seniorityLevelId, String search, PageQuery pageQuery) {
        Page<EngineeringRole> page = repository.search(active, seniorityLevelId, SearchPattern.contains(search),
                pageQuery.toPageable(SORTABLE_FIELDS, DEFAULT_SORT));
        Map<UUID, SeniorityLevelReference> levels = seniorityLevels.findAll(
                page.getContent().stream().map(EngineeringRole::getSeniorityLevelId).toList());
        return PageResponse.from(page.map(role -> new EngineeringRoleSummaryResponse(role.getId(), role.getName(),
                role.getDescription(), levels.get(role.getSeniorityLevelId()), role.getDefaultDurationMinutes(),
                role.isActive(), role.getVersion())));
    }

    public EngineeringRoleResponse get(UUID id) {
        return toResponse(find(id));
    }

    @Transactional
    public EngineeringRoleResponse create(CreateEngineeringRoleRequest request) {
        requireSelectableLevel(request.seniorityLevelId(), null);
        return save(new EngineeringRole(request.name().strip(), normalize(request.description()),
                request.seniorityLevelId(), request.defaultDurationMinutes()));
    }

    @Transactional
    public EngineeringRoleResponse update(UUID id, UpdateEngineeringRoleRequest request) {
        EngineeringRole role = findForUpdate(id, request.version());
        requireSelectableLevel(request.seniorityLevelId(), role.getSeniorityLevelId());
        String name = request.name().strip();
        if (role.isActive() && repository.existsOtherActiveWithName(name, id)) {
            throw duplicateName(name);
        }
        role.update(name, normalize(request.description()), request.seniorityLevelId(),
                request.defaultDurationMinutes());
        return save(role);
    }

    @Transactional
    public EngineeringRoleResponse changeStatus(UUID id, ChangeStatusRequest request) {
        EngineeringRole role = findForUpdate(id, request.version());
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
        return save(role);
    }

    /** Replaces the whole set. The role's version is checked and incremented, also when only a weight changes. */
    @Transactional
    public EngineeringRoleResponse replaceCompetencies(UUID id, ReplaceRoleCompetenciesRequest request) {
        EngineeringRole role = findForUpdate(id, request.version());
        List<RoleCompetencyRequest> items = request.competencies();
        validateCompetencies(role, items);

        List<RoleCompetency> replacement = new ArrayList<>();
        for (int index = 0; index < items.size(); index++) {
            RoleCompetencyRequest item = items.get(index);
            replacement.add(new RoleCompetency(item.competencyId(), item.weight(), item.mandatory(),
                    item.minimumScore(), item.expectedScore(), index));
        }
        role.replaceCompetencies(replacement);
        return save(role);
    }

    private void validateCompetencies(EngineeringRole role, List<RoleCompetencyRequest> items) {
        Set<UUID> selected = role.getCompetencies().stream()
                .map(RoleCompetency::getCompetencyId)
                .collect(Collectors.toSet());
        Map<UUID, CompetencyReference> found = competencies.findAll(
                items.stream().map(RoleCompetencyRequest::competencyId).toList());
        List<Violation> violations = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();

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
    private void requireSelectableLevel(UUID seniorityLevelId, UUID currentSeniorityLevelId) {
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
        Map<UUID, CompetencyReference> found = competencies.findAll(
                selected.stream().map(RoleCompetency::getCompetencyId).toList());
        List<RoleCompetencyResponse> items = selected.stream()
                .map(item -> new RoleCompetencyResponse(found.get(item.getCompetencyId()), item.getWeight(),
                        item.isMandatory(), item.getMinimumScore(), item.getExpectedScore()))
                .toList();
        return new EngineeringRoleResponse(role.getId(), role.getName(), role.getDescription(), level,
                role.getDefaultDurationMinutes(), role.isActive(), role.getVersion(), role.totalWeight(), items);
    }

    private EngineeringRole find(UUID id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Engineering role", id));
    }

    /** Rejects edits based on outdated data; changes made after this check are caught by the entity's version. */
    private EngineeringRole findForUpdate(UUID id, Long expectedVersion) {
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
