package com.lean.techgauge.questionbank;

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
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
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

    QuestionService(QuestionRepository questions, QuestionVersionRepository versions, CompetencyLookup competencies,
            SeniorityLevelLookup seniorityLevels) {
        this.questions = questions;
        this.versions = versions;
        this.competencies = competencies;
        this.seniorityLevels = seniorityLevels;
    }

    public PageResponse<QuestionSummaryResponse> list(QuestionFilter filter, PageQuery pageQuery) {
        Page<Question> page = questions.search(filter.competencyId(), filter.seniorityLevelId(), filter.type(),
                filter.difficulty(), filter.status(), tagFilter(filter.tag()),
                SearchPattern.contains(filter.search()), pageQuery.toPageable(SORTABLE_FIELDS, DEFAULT_SORT));
        References references = references(page.getContent());
        return PageResponse.from(page.map(references::summary));
    }

    public QuestionResponse get(UUID id) {
        Question question = find(id);
        return toResponse(question, currentVersion(question));
    }

    public PageResponse<QuestionVersionSummaryResponse> listVersions(UUID id, PageQuery pageQuery) {
        find(id);
        return PageResponse.from(versions.findByQuestionId(id, pageQuery.toPageable(Set.of(VERSION_SORT), VERSION_SORT))
                .map(QuestionVersionSummaryResponse::from));
    }

    public QuestionVersionResponse getVersion(UUID id, UUID versionId) {
        find(id);
        return versions.findByIdAndQuestionId(versionId, id)
                .map(QuestionVersionResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Question version", versionId));
    }

    @Transactional
    public QuestionResponse create(CreateQuestionRequest request) {
        requireSelectableReferences(request.competencyId(), request.seniorityLevelIds(), null);
        Question question = questions.saveAndFlush(new Question(request.title().strip(), request.competencyId(),
                request.type(), request.difficulty(), request.estimatedDurationMinutes(),
                Set.copyOf(request.seniorityLevelIds()), normalizeTags(request.tags())));
        QuestionVersion first = versions.saveAndFlush(
                new QuestionVersion(question.getId(), question.getCurrentVersionNumber(), normalize(request.content())));
        return toResponse(question, first);
    }

    @Transactional
    public QuestionResponse update(UUID id, UpdateQuestionRequest request) {
        Question question = findEditable(id, request.version());
        requireSelectableReferences(request.competencyId(), request.seniorityLevelIds(), question);
        question.update(request.title().strip(), request.competencyId(), request.type(), request.difficulty(),
                request.estimatedDurationMinutes(), Set.copyOf(request.seniorityLevelIds()),
                normalizeTags(request.tags()));
        Question saved = questions.saveAndFlush(question);
        return toResponse(saved, currentVersion(saved));
    }

    /** Adds a content version and makes it current. */
    @Transactional
    public QuestionResponse createVersion(UUID id, CreateQuestionVersionRequest request) {
        Question question = findEditable(id, request.version());
        int number = question.advanceVersion();
        Question saved = questions.saveAndFlush(question);
        QuestionVersion version = versions.saveAndFlush(new QuestionVersion(id, number, normalize(request.content())));
        return toResponse(saved, version);
    }

    /** Setting the current status again succeeds without changing the question. */
    @Transactional
    public QuestionResponse changeStatus(UUID id, ChangeQuestionStatusRequest request) {
        Question question = findForUpdate(id, request.version());
        QuestionStatus target = request.status();
        if (question.getStatus() != target) {
            if (!question.getStatus().canChangeTo(target)) {
                throw new ConflictException("A question cannot change from %s to %s."
                        .formatted(question.getStatus(), target));
            }
            question.setStatus(target);
            question = questions.saveAndFlush(question);
        }
        return toResponse(question, currentVersion(question));
    }

    /** A reference can be kept after it was deactivated, but only active ones can be newly selected. */
    private void requireSelectableReferences(UUID competencyId, List<UUID> levelIds, Question current) {
        List<Violation> violations = new ArrayList<>();

        CompetencyReference competency = competencies.findAll(List.of(competencyId)).get(competencyId);
        if (competency == null) {
            violations.add(new Violation("competencyId", "does not refer to an existing competency"));
        } else if (!competency.active() && (current == null || !competencyId.equals(current.getCompetencyId()))) {
            violations.add(new Violation("competencyId", "refers to an inactive competency"));
        }

        Set<UUID> selected = current == null ? Set.of() : current.getSeniorityLevelIds();
        Map<UUID, SeniorityLevelReference> found = seniorityLevels.findAll(levelIds);
        Set<UUID> seen = new HashSet<>();
        for (int index = 0; index < levelIds.size(); index++) {
            UUID levelId = levelIds.get(index);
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
        Map<UUID, CompetencyReference> competencyById = competencies.findAll(
                page.stream().map(Question::getCompetencyId).distinct().toList());
        Map<UUID, SeniorityLevelReference> levelById = seniorityLevels.findAll(
                page.stream().flatMap(question -> question.getSeniorityLevelIds().stream()).distinct().toList());
        return new References(competencyById, levelById);
    }

    private record References(
            Map<UUID, CompetencyReference> competencyById, Map<UUID, SeniorityLevelReference> levelById) {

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

    private Question find(UUID id) {
        return questions.findById(id).orElseThrow(() -> new ResourceNotFoundException("Question", id));
    }

    /** Rejects edits based on outdated data; changes made after this check are caught by the entity's version. */
    private Question findForUpdate(UUID id, Long expectedVersion) {
        Question question = find(id);
        if (!question.getVersion().equals(expectedVersion)) {
            throw ConflictException.staleVersion();
        }
        return question;
    }

    private Question findEditable(UUID id, Long expectedVersion) {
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
        return tag == null || tag.isBlank() ? null : tag.strip().toLowerCase(Locale.ROOT);
    }
}
