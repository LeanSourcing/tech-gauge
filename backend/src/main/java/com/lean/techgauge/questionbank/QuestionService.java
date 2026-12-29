package com.lean.techgauge.questionbank;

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
import com.lean.techgauge.common.TextRules;
import com.lean.techgauge.competency.CompetencyLookup;
import com.lean.techgauge.competency.CompetencyReference;
import com.lean.techgauge.seniority.SeniorityLevelLookup;
import com.lean.techgauge.seniority.SeniorityLevelReference;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The question bank.
 *
 * <p>Rules: new questions start in DRAFT with content version 1. Metadata is edited in place; every content change
 * adds an immutable version and increments the question's version. Archived questions are read-only until they are
 * reactivated. Inactive competencies and seniority levels cannot be newly selected, but existing selections remain
 * and are shown with {@code active = false}.
 */
@Service
@Transactional(readOnly = true)
class QuestionService {

    private static final String DEFAULT_SORT = "title";
    private static final Set<String> SORTABLE_FIELDS = Set.of(DEFAULT_SORT, "createdAt", "updatedAt");
    private static final String VERSION_SORT = "versionNumber";

    private static final Comparator<SeniorityLevelReference> LEVEL_ORDER =
            Comparator.comparingInt(SeniorityLevelReference::displayOrder).thenComparing(SeniorityLevelReference::code);

    private final QuestionRepository questions;
    private final QuestionVersionRepository versions;
    private final CompetencyLookup competencies;
    private final SeniorityLevelLookup seniorityLevels;
    private final AuditTrail audit;

    QuestionService(QuestionRepository questions, QuestionVersionRepository versions, CompetencyLookup competencies,
            SeniorityLevelLookup seniorityLevels, AuditTrail audit) {
        this.questions = questions;
        this.versions = versions;
        this.competencies = competencies;
        this.seniorityLevels = seniorityLevels;
        this.audit = audit;
    }

    public PageResponse<QuestionSummaryResponse> list(QuestionFilter filter, PageQuery pageQuery) {
        Page<Question> page = questions.search(filter.competencyId(), filter.seniorityLevelId(), filter.type(),
                filter.difficulty(), filter.status(), tagFilter(filter.tag()),
                SearchPattern.contains(filter.search()), pageQuery.toPageable(SORTABLE_FIELDS, DEFAULT_SORT));
        References references = references(page.getContent());
        return PageResponse.from(page.map(references::summary));
    }

    public QuestionResponse get(Long id) {
        Question question = find(id);
        return toResponse(question, currentVersion(question));
    }

    public PageResponse<QuestionVersionSummaryResponse> listVersions(Long id, PageQuery pageQuery) {
        find(id);
        return PageResponse.from(versions.findByQuestionId(id, pageQuery.toPageable(Set.of(VERSION_SORT), VERSION_SORT))
                .map(QuestionVersionSummaryResponse::from));
    }

    public QuestionVersionResponse getVersion(Long id, Long versionId) {
        find(id);
        return versions.findByIdAndQuestionId(versionId, id)
                .map(QuestionVersionResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Question version", versionId));
    }

    @Transactional
    public QuestionResponse create(CreateQuestionRequest request, Long actorId) {
        requireSelectableReferences(request.competencyId(), request.seniorityLevelIds(), null);
        Question question = questions.saveAndFlush(new Question(request.title().strip(), request.competencyId(),
                request.type(), request.difficulty(), request.estimatedDurationMinutes(),
                Set.copyOf(request.seniorityLevelIds()), normalizeTags(request.tags())));
        QuestionVersion first = versions.saveAndFlush(
                new QuestionVersion(question.getId(), question.getCurrentVersionNumber(), normalize(request.content())));
        audit.record(actorId, AuditAction.QUESTION_CREATED, question.getId(), AuditDetails.create()
                .with("competencyId", question.getCompetencyId())
                .withAll("seniorityLevelIds", question.getSeniorityLevelIds())
                .with("type", question.getType())
                .with("versionNumber", first.getVersionNumber()));
        return toResponse(question, first);
    }

    @Transactional
    public QuestionResponse update(Long id, UpdateQuestionRequest request, Long actorId) {
        Question question = findEditable(id, request.version());
        requireSelectableReferences(request.competencyId(), request.seniorityLevelIds(), question);
        String title = request.title().strip();
        Set<Long> levelIds = Set.copyOf(request.seniorityLevelIds());
        Set<String> tags = normalizeTags(request.tags());
        AuditDetails changes = AuditDetails.create()
                .compare("title", question.getTitle(), title)
                .compare("competencyId", question.getCompetencyId(), request.competencyId())
                .compare("type", question.getType(), request.type())
                .compare("difficulty", question.getDifficulty(), request.difficulty())
                .compare("estimatedDurationMinutes", question.getEstimatedDurationMinutes(),
                        request.estimatedDurationMinutes())
                .compare("seniorityLevelIds", Set.copyOf(question.getSeniorityLevelIds()), levelIds)
                .compare("tags", Set.copyOf(question.getTags()), tags);
        question.update(title, request.competencyId(), request.type(), request.difficulty(),
                request.estimatedDurationMinutes(), levelIds, tags);
        Question saved = questions.saveAndFlush(question);
        if (changes.hasChanges()) {
            audit.record(actorId, AuditAction.QUESTION_UPDATED, id, changes);
        }
        return toResponse(saved, currentVersion(saved));
    }

    /** Adds a content version and makes it current. */
    @Transactional
    public QuestionResponse createVersion(Long id, CreateQuestionVersionRequest request, Long actorId) {
        Question question = findEditable(id, request.version());
        int number = question.advanceVersion();
        Question saved = questions.saveAndFlush(question);
        QuestionVersion version = versions.saveAndFlush(new QuestionVersion(id, number, normalize(request.content())));
        audit.record(actorId, AuditAction.QUESTION_VERSION_CREATED, id, AuditDetails.create()
                .with("versionNumber", number)
                .with("questionVersionId", version.getId()));
        return toResponse(saved, version);
    }

    /** Setting the current status again succeeds without changing the question. */
    @Transactional
    public QuestionResponse changeStatus(Long id, ChangeQuestionStatusRequest request, Long actorId) {
        Question question = findForUpdate(id, request.version());
        QuestionStatus target = request.status();
        QuestionStatus before = question.getStatus();
        if (before != target) {
            if (!before.canChangeTo(target)) {
                throw new ConflictException("A question cannot change from %s to %s.".formatted(before, target));
            }
            question.setStatus(target);
            question = questions.saveAndFlush(question);
            audit.record(actorId, AuditAction.QUESTION_STATUS_CHANGED, id,
                    AuditDetails.create().fromTo(before, target));
        }
        return toResponse(question, currentVersion(question));
    }

    /** A reference can be kept after it was deactivated, but only active ones can be newly selected. */
    private void requireSelectableReferences(Long competencyId, List<Long> levelIds, Question current) {
        List<Violation> violations = new ArrayList<>();

        CompetencyReference competency = competencies.findAll(List.of(competencyId)).get(competencyId);
        if (competency == null) {
            violations.add(new Violation("competencyId", "does not refer to an existing competency"));
        } else if (!competency.active() && (current == null || !competencyId.equals(current.getCompetencyId()))) {
            violations.add(new Violation("competencyId", "refers to an inactive competency"));
        }

        Set<Long> selected = current == null ? Set.of() : current.getSeniorityLevelIds();
        Map<Long, SeniorityLevelReference> found = seniorityLevels.findAll(levelIds);
        Set<Long> seen = new HashSet<>();
        for (int index = 0; index < levelIds.size(); index++) {
            Long levelId = levelIds.get(index);
            String field = "seniorityLevelIds[%d]".formatted(index);
            SeniorityLevelReference level = found.get(levelId);
            if (!seen.add(levelId)) {
                violations.add(new Violation(field, "is listed more than once"));
            } else if (level == null) {
                violations.add(new Violation(field, "does not refer to an existing seniority level"));
            } else if (!level.active() && !selected.contains(levelId)) {
                violations.add(new Violation(field, "refers to an inactive seniority level"));
            }
        }
        if (!violations.isEmpty()) {
            throw new InvalidFieldException(violations);
        }
    }

    private QuestionResponse toResponse(Question question, QuestionVersion currentVersion) {
        return QuestionResponse.of(references(List.of(question)).summary(question), currentVersion);
    }

    /** Loads the competencies and seniority levels of all given questions with one query each. */
    private References references(Collection<Question> page) {
        Map<Long, CompetencyReference> competencyById = competencies.findAll(
                page.stream().map(Question::getCompetencyId).distinct().toList());
        Map<Long, SeniorityLevelReference> levelById = seniorityLevels.findAll(
                page.stream().flatMap(question -> question.getSeniorityLevelIds().stream()).distinct().toList());
        return new References(competencyById, levelById);
    }

    private record References(
            Map<Long, CompetencyReference> competencyById, Map<Long, SeniorityLevelReference> levelById) {

        QuestionSummaryResponse summary(Question question) {
            List<SeniorityLevelReference> levels = question.getSeniorityLevelIds().stream()
                    .map(levelById::get)
                    .sorted(LEVEL_ORDER)
                    .toList();
            return new QuestionSummaryResponse(question.getId(), question.getTitle(),
                    competencyById.get(question.getCompetencyId()), question.getType(), question.getDifficulty(),
                    question.getEstimatedDurationMinutes(), levels, new TreeSet<>(question.getTags()).stream().toList(),
                    question.getStatus(), question.getCurrentVersionNumber(), question.getVersion(),
                    question.getCreatedAt(), question.getUpdatedAt());
        }
    }

    private QuestionVersion currentVersion(Question question) {
        return versions.findByQuestionIdAndVersionNumber(question.getId(), question.getCurrentVersionNumber())
                .orElseThrow(() -> new IllegalStateException("Missing current version of question " + question.getId()));
    }

    private Question find(Long id) {
        return questions.findById(id).orElseThrow(() -> new ResourceNotFoundException("Question", id));
    }

    /** Rejects edits based on outdated data; changes made after this check are caught by the entity's version. */
    private Question findForUpdate(Long id, Long expectedVersion) {
        Question question = find(id);
        if (!question.getVersion().equals(expectedVersion)) {
            throw ConflictException.staleVersion();
        }
        return question;
    }

    private Question findEditable(Long id, Long expectedVersion) {
        Question question = findForUpdate(id, expectedVersion);
        if (question.getStatus() == QuestionStatus.ARCHIVED) {
            throw new ConflictException("An archived question cannot be changed. Reactivate it first.");
        }
        return question;
    }

    private static QuestionContent normalize(QuestionContentRequest content) {
        String scenario = content.practicalScenario();
        List<String> followUps = content.followUpQuestions() == null ? List.of()
                : content.followUpQuestions().stream().map(String::strip).toList();
        return new QuestionContent(content.questionText().strip(), content.expectedAnswer().strip(),
                content.rubric().levels().stream().map(String::strip).toList(),
                scenario == null || scenario.isBlank() ? null : scenario.strip(), followUps);
    }

    /** Tags are a set: case and duplicates are ignored. */
    private static Set<String> normalizeTags(List<String> tags) {
        if (tags == null) {
            return Set.of();
        }
        Set<String> normalized = new HashSet<>();
        tags.forEach(tag -> normalized.add(tag.toLowerCase(Locale.ROOT)));
        return normalized;
    }

    /** An empty tag filter is ignored, like the other filters. */
    private static String tagFilter(String tag) {
        if (tag == null || tag.isBlank()) {
            return null;
        }
        if (TextRules.containsInvalidSearchCharacter(tag)) {
            throw new InvalidFieldException("tag", "must not contain control or invalid characters");
        }
        return tag.strip().toLowerCase(Locale.ROOT);
    }
}
