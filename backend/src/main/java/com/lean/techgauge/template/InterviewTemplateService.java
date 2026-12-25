package com.lean.techgauge.template;

import com.lean.techgauge.audit.AuditAction;
import com.lean.techgauge.audit.AuditDetails;
import com.lean.techgauge.audit.AuditTrail;
import com.lean.techgauge.common.ConflictException;
import com.lean.techgauge.common.InvalidFieldException;
import com.lean.techgauge.common.InvalidFieldException.Violation;
import com.lean.techgauge.common.PageQuery;
import com.lean.techgauge.common.PageResponse;
import com.lean.techgauge.common.ResourceNotFoundException;
import com.lean.techgauge.common.SearchPattern;
import com.lean.techgauge.competency.CompetencyLookup;
import com.lean.techgauge.competency.CompetencyReference;
import com.lean.techgauge.engineeringrole.EngineeringRoleLookup;
import com.lean.techgauge.engineeringrole.EngineeringRoleReference;
import com.lean.techgauge.engineeringrole.RoleCompetencyReference;
import com.lean.techgauge.questionbank.QuestionLookup;
import com.lean.techgauge.questionbank.QuestionReference;
import com.lean.techgauge.questionbank.QuestionStatus;
import com.lean.techgauge.questionbank.QuestionVersionReference;
import com.lean.techgauge.seniority.SeniorityLevelLookup;
import com.lean.techgauge.seniority.SeniorityLevelReference;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Interview templates: a role, a weighted competency set and an ordered list of question versions.
 *
 * <p>Rules: names are unique among templates that are not archived, ignoring case. New templates are drafts with the
 * active competencies of their role. Weights are whole percentages whose total never exceeds 100. A template can be
 * activated only when its role is active, its weights total 100, it has questions, every competency has a question and
 * every question belongs to one of its competencies; an active template must keep meeting the rules about its
 * content. Archived templates are read-only. Only active questions, and only active roles and competencies, can be
 * newly selected; existing selections remain and are flagged.
 */
@Service
@Transactional(readOnly = true)
class InterviewTemplateService {

    static final int REQUIRED_TOTAL_WEIGHT = 100;

    /** Identity columns start at 1, so no template has this ID. */
    private static final Long NO_TEMPLATE = 0L;

    private static final String DEFAULT_SORT = "name";
    private static final Set<String> SORTABLE_FIELDS = Set.of(DEFAULT_SORT, "durationMinutes", "createdAt",
            "updatedAt");

    private final InterviewTemplateRepository repository;
    private final EngineeringRoleLookup roles;
    private final SeniorityLevelLookup seniorityLevels;
    private final CompetencyLookup competencies;
    private final QuestionLookup questions;
    private final AuditTrail audit;

    InterviewTemplateService(InterviewTemplateRepository repository, EngineeringRoleLookup roles,
            SeniorityLevelLookup seniorityLevels, CompetencyLookup competencies, QuestionLookup questions,
            AuditTrail audit) {
        this.repository = repository;
        this.roles = roles;
        this.seniorityLevels = seniorityLevels;
        this.competencies = competencies;
        this.questions = questions;
        this.audit = audit;
    }

    public PageResponse<InterviewTemplateSummaryResponse> list(Long engineeringRoleId, Long seniorityLevelId,
            TemplateStatus status, String search, PageQuery pageQuery) {
        List<Long> roleIds = seniorityLevelId == null ? List.of() : roles.findIdsBySeniorityLevel(seniorityLevelId);
        if (seniorityLevelId != null && roleIds.isEmpty()) {
            return PageResponse.from(Page.empty(pageQuery.toPageable(SORTABLE_FIELDS, DEFAULT_SORT)));
        }
        Page<InterviewTemplate> page = repository.search(engineeringRoleId, seniorityLevelId != null,
                roleIds.isEmpty() ? List.of(0L) : roleIds, status, SearchPattern.contains(search),
                pageQuery.toPageable(SORTABLE_FIELDS, DEFAULT_SORT));

        Map<Long, EngineeringRoleReference> foundRoles = roles.findAll(
                page.getContent().stream().map(InterviewTemplate::getEngineeringRoleId).toList());
        Map<Long, SeniorityLevelReference> levels = seniorityLevels.findAll(
                foundRoles.values().stream().map(EngineeringRoleReference::seniorityLevelId).toList());
        return PageResponse.from(page.map(template -> {
            EngineeringRoleReference role = foundRoles.get(template.getEngineeringRoleId());
            return new InterviewTemplateSummaryResponse(template.getId(), template.getName(), role,
                    levels.get(role.seniorityLevelId()), template.getDurationMinutes(), template.getStatus(),
                    template.getCompetencies().size(), template.getQuestions().size(), template.getVersion(),
                    template.getCreatedAt(), template.getUpdatedAt());
        }));
    }

    public InterviewTemplateResponse get(Long id) {
        return toResponse(find(id));
    }

    @Transactional
    public InterviewTemplateResponse create(CreateInterviewTemplateRequest request, Long actorId) {
        EngineeringRoleReference role = requireSelectableRole(request.engineeringRoleId(), null);
        String name = request.name().strip();
        if (repository.existsOtherCurrentWithName(name, NO_TEMPLATE)) {
            throw duplicateName(name);
        }
        int duration = request.durationMinutes() != null
                ? request.durationMinutes()
                : role.defaultDurationMinutes();
        InterviewTemplate template = new InterviewTemplate(name, normalize(request.description()), role.id(), duration);
        template.replaceCompetencies(copyActiveCompetencies(role.id()));
        InterviewTemplateResponse created = save(template);
        audit.record(actorId, AuditAction.TEMPLATE_CREATED, created.id(),
                AuditDetails.create().with("engineeringRoleId", role.id()));
        return created;
    }

    @Transactional
    public InterviewTemplateResponse update(Long id, UpdateInterviewTemplateRequest request, Long actorId) {
        InterviewTemplate template = findEditable(id, request.version());
        requireSelectableRole(request.engineeringRoleId(), template.getEngineeringRoleId());
        String name = request.name().strip();
        if (repository.existsOtherCurrentWithName(name, id)) {
            throw duplicateName(name);
        }
        String description = normalize(request.description());
        AuditDetails changes = AuditDetails.create()
                .compare("name", template.getName(), name)
                .compare("description", template.getDescription(), description)
                .compare("engineeringRoleId", template.getEngineeringRoleId(), request.engineeringRoleId())
                .compare("durationMinutes", template.getDurationMinutes(), request.durationMinutes());
        template.update(name, description, request.engineeringRoleId(), request.durationMinutes());
        InterviewTemplateResponse saved = save(template);
        if (changes.hasChanges()) {
            audit.record(actorId, AuditAction.TEMPLATE_UPDATED, id, changes);
        }
        return saved;
    }

    /** Setting the current status again succeeds without changing the template. */
    @Transactional
    public InterviewTemplateResponse changeStatus(Long id, ChangeTemplateStatusRequest request, Long actorId) {
        InterviewTemplate template = findForUpdate(id, request.version());
        TemplateStatus target = request.status();
        if (template.getStatus() == target) {
            return toResponse(template);
        }
        if (!template.getStatus().canChangeTo(target)) {
            throw new ConflictException("A template cannot change from %s to %s."
                    .formatted(template.getStatus(), target));
        }
        if (target == TemplateStatus.ACTIVE) {
            List<String> issues = activationIssues(template, references(template));
            if (!issues.isEmpty()) {
                throw new ConflictException("The template cannot be activated: " + String.join("; ", issues) + ".");
            }
            if (template.getStatus() == TemplateStatus.ARCHIVED
                    && repository.existsOtherCurrentWithName(template.getName(), id)) {
                throw duplicateName(template.getName());
            }
        }
        TemplateStatus before = template.getStatus();
        template.setStatus(target);
        InterviewTemplateResponse saved = save(template);
        audit.record(actorId, AuditAction.TEMPLATE_STATUS_CHANGED, id, AuditDetails.create().fromTo(before, target));
        return saved;
    }

    /** Replaces the whole set. The template's version is checked and incremented, also when only a weight changes. */
    @Transactional
    public InterviewTemplateResponse replaceCompetencies(Long id, ReplaceTemplateCompetenciesRequest request,
            Long actorId) {
        InterviewTemplate template = findEditable(id, request.version());
        List<TemplateCompetencyRequest> items = request.competencies();
        validateCompetencies(template, items);
        Map<Long, CompetencySettings> before = competencySettings(template.getCompetencies());

        List<TemplateCompetency> replacement = new ArrayList<>();
        for (int index = 0; index < items.size(); index++) {
            TemplateCompetencyRequest item = items.get(index);
            replacement.add(new TemplateCompetency(item.competencyId(), item.weight(), item.mandatory(),
                    item.minimumScore(), index));
        }
        template.replaceCompetencies(replacement);
        requireActiveTemplateStaysComplete(template, "competencies");
        InterviewTemplateResponse saved = save(template);
        AuditDetails changes = AuditDetails.create().listChanges(before, competencySettings(replacement));
        if (changes.hasChanges()) {
            audit.record(actorId, AuditAction.TEMPLATE_COMPETENCIES_CHANGED, id, changes);
        }
        return saved;
    }

    /** Replaces the whole list. The template's version is checked and incremented. */
    @Transactional
    public InterviewTemplateResponse replaceQuestions(Long id, ReplaceTemplateQuestionsRequest request,
            Long actorId) {
        InterviewTemplate template = findEditable(id, request.version());
        Map<Long, QuestionSettings> before = questionSettings(template.getQuestions());
        List<TemplateQuestionRequest> items = request.questions();
        Map<Long, QuestionReference> found = questions.findAll(
                items.stream().map(TemplateQuestionRequest::questionId).toList());
        Map<Long, Long> selectedVersions = template.getQuestions().stream()
                .collect(Collectors.toMap(TemplateQuestion::getQuestionId, TemplateQuestion::getQuestionVersionId));
        Set<Long> templateCompetencies = competencyIds(template);
        List<Violation> violations = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        List<TemplateQuestion> replacement = new ArrayList<>();

        for (int index = 0; index < items.size(); index++) {
            TemplateQuestionRequest item = items.get(index);
            String prefix = "questions[%d].".formatted(index);
            QuestionReference question = found.get(item.questionId());
            if (!seen.add(item.questionId())) {
                violations.add(new Violation(prefix + "questionId", "is listed more than once"));
                continue;
            }
            if (question == null) {
                violations.add(new Violation(prefix + "questionId", "does not refer to an existing question"));
                continue;
            }
            Long selected = selectedVersions.get(item.questionId());
            if (selected == null) {
                if (question.status() != QuestionStatus.ACTIVE) {
                    violations.add(new Violation(prefix + "questionId", "refers to a question that is not active"));
                } else if (!templateCompetencies.contains(question.competencyId())) {
                    violations.add(new Violation(prefix + "questionId",
                            "belongs to a competency that is not in the template"));
                }
            }
            Long version = item.questionVersionId() != null
                    ? item.questionVersionId()
                    : Objects.requireNonNullElse(selected, question.currentVersionId());
            if (!version.equals(selected) && !version.equals(question.currentVersionId())) {
                violations.add(new Violation(prefix + "questionVersionId",
                        "must be the version already in the template or the question's current version"));
            }
            replacement.add(new TemplateQuestion(item.questionId(), version, item.allocatedDurationMinutes(), index));
        }
        if (!violations.isEmpty()) {
            throw new InvalidFieldException(violations);
        }
        template.replaceQuestions(replacement);
        requireActiveTemplateStaysComplete(template, "questions");
        InterviewTemplateResponse saved = save(template);
        AuditDetails changes = AuditDetails.create().listChanges(before, questionSettings(replacement));
        if (changes.hasChanges()) {
            audit.record(actorId, AuditAction.TEMPLATE_QUESTIONS_CHANGED, id, changes);
        }
        return saved;
    }

    /** A competency's settings in a template, compared but not stored in the audit entry. */
    private record CompetencySettings(int weight, boolean mandatory, Integer minimumScore) {
    }

    /** A question's settings in a template, compared but not stored in the audit entry. */
    private record QuestionSettings(Long questionVersionId, Integer allocatedDurationMinutes) {
    }

    /** In the template's order: the lists are loaded and replaced in their display order. */
    private static Map<Long, CompetencySettings> competencySettings(List<TemplateCompetency> items) {
        Map<Long, CompetencySettings> settings = new LinkedHashMap<>();
        items.forEach(item -> settings.put(item.getCompetencyId(),
                new CompetencySettings(item.getWeight(), item.isMandatory(), item.getMinimumScore())));
        return settings;
    }

    private static Map<Long, QuestionSettings> questionSettings(List<TemplateQuestion> items) {
        Map<Long, QuestionSettings> settings = new LinkedHashMap<>();
        items.forEach(item -> settings.put(item.getQuestionId(),
                new QuestionSettings(item.getQuestionVersionId(), item.getAllocatedDurationMinutes())));
        return settings;
    }

    private void validateCompetencies(InterviewTemplate template, List<TemplateCompetencyRequest> items) {
        Set<Long> selected = competencyIds(template);
        Map<Long, CompetencyReference> found = competencies.findAll(
                items.stream().map(TemplateCompetencyRequest::competencyId).toList());
        List<Violation> violations = new ArrayList<>();
        Set<Long> seen = new HashSet<>();

        for (int index = 0; index < items.size(); index++) {
            TemplateCompetencyRequest item = items.get(index);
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
        }
        int total = items.stream().mapToInt(TemplateCompetencyRequest::weight).sum();
        if (total > REQUIRED_TOTAL_WEIGHT) {
            violations.add(new Violation("competencies",
                    "weights must not total more than %d; they total %d".formatted(REQUIRED_TOTAL_WEIGHT, total)));
        }
        if (!violations.isEmpty()) {
            throw new InvalidFieldException(violations);
        }
    }

    /** An active template must keep meeting the rules about its content, so that it stays usable for interviews. */
    private void requireActiveTemplateStaysComplete(InterviewTemplate template, String field) {
        if (template.getStatus() == TemplateStatus.ACTIVE) {
            List<String> issues = contentIssues(template, references(template));
            if (!issues.isEmpty()) {
                throw new InvalidFieldException(issues.stream()
                        .map(issue -> new Violation(field, "an active template must stay complete: " + issue))
                        .toList());
            }
        }
    }

    /** What prevents activation: an inactive role and the content issues. */
    private static List<String> activationIssues(InterviewTemplate template, References references) {
        List<String> issues = new ArrayList<>();
        EngineeringRoleReference role = references.role();
        if (!role.active()) {
            issues.add("the engineering role %s is inactive".formatted(role.name()));
        }
        issues.addAll(contentIssues(template, references));
        return issues;
    }

    /** Archived questions are not issues: they stay in the template and are flagged. */
    private static List<String> contentIssues(InterviewTemplate template, References references) {
        List<String> issues = new ArrayList<>();
        int total = totalWeight(template);
        if (total != REQUIRED_TOTAL_WEIGHT) {
            issues.add("the competency weights total %d instead of %d".formatted(total, REQUIRED_TOTAL_WEIGHT));
        }
        if (template.getQuestions().isEmpty()) {
            issues.add("it has no questions");
        }
        Map<Long, Long> questionCounts = references.questionCounts(template);
        for (TemplateCompetency competency : template.getCompetencies()) {
            if (questionCounts.getOrDefault(competency.getCompetencyId(), 0L) == 0) {
                issues.add("the competency %s has no questions"
                        .formatted(references.competencies().get(competency.getCompetencyId()).name()));
            }
        }
        Set<Long> templateCompetencies = competencyIds(template);
        for (TemplateQuestion item : template.getQuestions()) {
            QuestionReference question = references.questions().get(item.getQuestionId());
            if (!templateCompetencies.contains(question.competencyId())) {
                issues.add("the question %s belongs to a competency that is not in the template"
                        .formatted(question.title()));
            }
        }
        return issues;
    }

    private List<TemplateCompetency> copyActiveCompetencies(Long roleId) {
        List<RoleCompetencyReference> roleCompetencies = roles.findCompetencies(roleId);
        Map<Long, CompetencyReference> found = competencies.findAll(
                roleCompetencies.stream().map(RoleCompetencyReference::competencyId).toList());
        List<RoleCompetencyReference> active = roleCompetencies.stream()
                .filter(item -> found.get(item.competencyId()).active())
                .toList();
        List<TemplateCompetency> copy = new ArrayList<>();
        for (int index = 0; index < active.size(); index++) {
            RoleCompetencyReference item = active.get(index);
            copy.add(new TemplateCompetency(item.competencyId(), item.weight(), item.mandatory(), item.minimumScore(),
                    index));
        }
        return copy;
    }

    /** A role can be kept after it was deactivated, but only an active role can be newly selected. */
    private EngineeringRoleReference requireSelectableRole(Long roleId, Long currentRoleId) {
        EngineeringRoleReference role = roles.find(roleId)
                .orElseThrow(() -> new InvalidFieldException(
                        "engineeringRoleId", "does not refer to an existing engineering role"));
        if (!role.active() && !Objects.equals(roleId, currentRoleId)) {
            throw new InvalidFieldException("engineeringRoleId", "refers to an inactive engineering role");
        }
        return role;
    }

    /**
     * Everything the template refers to, loaded with one query per module. The foreign keys guarantee that every
     * competency, question and question version the template refers to exists, so the maps always hold them; the
     * code using them does not check again.
     */
    private References references(InterviewTemplate template) {
        EngineeringRoleReference role = roles.find(template.getEngineeringRoleId())
                .orElseThrow(() -> new IllegalStateException("Missing role " + template.getEngineeringRoleId()));
        Map<Long, QuestionReference> foundQuestions = questions.findAll(
                template.getQuestions().stream().map(TemplateQuestion::getQuestionId).toList());
        Map<Long, QuestionVersionReference> versions = questions.findVersions(
                template.getQuestions().stream().map(TemplateQuestion::getQuestionVersionId).toList());
        Map<Long, CompetencyReference> foundCompetencies = competencies.findAll(Stream.concat(
                        template.getCompetencies().stream().map(TemplateCompetency::getCompetencyId),
                        foundQuestions.values().stream().map(QuestionReference::competencyId))
                .collect(Collectors.toSet()));
        return new References(role, foundCompetencies, foundQuestions, versions);
    }

    private record References(
            EngineeringRoleReference role,
            Map<Long, CompetencyReference> competencies,
            Map<Long, QuestionReference> questions,
            Map<Long, QuestionVersionReference> versions) {

        /** The template's questions per competency, by each question's current competency. */
        Map<Long, Long> questionCounts(InterviewTemplate template) {
            return template.getQuestions().stream()
                    .map(item -> questions.get(item.getQuestionId()).competencyId())
                    .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        }
    }

    private InterviewTemplateResponse toResponse(InterviewTemplate template) {
        References references = references(template);
        SeniorityLevelReference level = seniorityLevels.find(references.role().seniorityLevelId())
                .orElseThrow(() -> new IllegalStateException(
                        "Missing seniority level " + references.role().seniorityLevelId()));
        Map<Long, Long> questionCounts = references.questionCounts(template);
        Set<Long> templateCompetencies = competencyIds(template);

        List<TemplateCompetencyResponse> competencyItems = template.getCompetencies().stream()
                .map(item -> new TemplateCompetencyResponse(references.competencies().get(item.getCompetencyId()),
                        item.getWeight(), item.isMandatory(), item.getMinimumScore(),
                        questionCounts.getOrDefault(item.getCompetencyId(), 0L).intValue()))
                .toList();
        List<TemplateQuestionResponse> questionItems = template.getQuestions().stream()
                .map(item -> {
                    QuestionReference question = references.questions().get(item.getQuestionId());
                    QuestionVersionReference version = references.versions().get(item.getQuestionVersionId());
                    return new TemplateQuestionResponse(question.id(), question.title(),
                            references.competencies().get(question.competencyId()),
                            templateCompetencies.contains(question.competencyId()), question.type(),
                            question.difficulty(), question.estimatedDurationMinutes(), question.status(),
                            version.id(), version.versionNumber(), question.currentVersionNumber(),
                            question.currentVersionId(),
                            !version.id().equals(question.currentVersionId()), item.getAllocatedDurationMinutes());
                })
                .toList();
        int allocated = template.getQuestions().stream()
                .map(TemplateQuestion::getAllocatedDurationMinutes)
                .filter(Objects::nonNull)
                .mapToInt(Integer::intValue)
                .sum();
        List<String> issues = template.getStatus() == TemplateStatus.ARCHIVED
                ? List.of()
                : activationIssues(template, references);
        return new InterviewTemplateResponse(template.getId(), template.getName(), template.getDescription(),
                references.role(), level, template.getDurationMinutes(), template.getStatus(), template.getVersion(),
                template.getCreatedAt(), template.getUpdatedAt(), totalWeight(template), allocated, competencyItems,
                questionItems, issues);
    }

    private static Set<Long> competencyIds(InterviewTemplate template) {
        return template.getCompetencies().stream()
                .map(TemplateCompetency::getCompetencyId)
                .collect(Collectors.toSet());
    }

    private static int totalWeight(InterviewTemplate template) {
        return template.getCompetencies().stream().mapToInt(TemplateCompetency::getWeight).sum();
    }

    private InterviewTemplate find(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Interview template", id));
    }

    /** Rejects edits based on outdated data; changes made after this check are caught by the entity's version. */
    private InterviewTemplate findForUpdate(Long id, Long expectedVersion) {
        InterviewTemplate template = find(id);
        if (!template.getVersion().equals(expectedVersion)) {
            throw ConflictException.staleVersion();
        }
        return template;
    }

    private InterviewTemplate findEditable(Long id, Long expectedVersion) {
        InterviewTemplate template = findForUpdate(id, expectedVersion);
        if (template.getStatus() == TemplateStatus.ARCHIVED) {
            throw new ConflictException("An archived template cannot be changed. Reactivate it first.");
        }
        return template;
    }

    /** Flushes so that the response contains the new version. */
    private InterviewTemplateResponse save(InterviewTemplate template) {
        return toResponse(repository.saveAndFlush(template));
    }

    private static ConflictException duplicateName(String name) {
        return new ConflictException("A template named %s is already in use.".formatted(name));
    }

    private static String normalize(String description) {
        return description == null || description.isBlank() ? null : description.strip();
    }
}
