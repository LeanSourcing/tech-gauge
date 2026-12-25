package com.lean.techgauge.interview;

import com.lean.techgauge.audit.AuditAction;
import com.lean.techgauge.audit.AuditDetails;
import com.lean.techgauge.audit.AuditTrail;
import com.lean.techgauge.candidate.CandidateApplicationReference;
import com.lean.techgauge.candidate.CandidateLookup;
import com.lean.techgauge.candidate.CandidateReference;
import com.lean.techgauge.common.ConflictException;
import com.lean.techgauge.common.InvalidFieldException;
import com.lean.techgauge.common.PageQuery;
import com.lean.techgauge.common.PageResponse;
import com.lean.techgauge.common.ResourceNotFoundException;
import com.lean.techgauge.competency.CompetencyLookup;
import com.lean.techgauge.competency.CompetencyReference;
import com.lean.techgauge.engineeringrole.EngineeringRoleLookup;
import com.lean.techgauge.engineeringrole.EngineeringRoleReference;
import com.lean.techgauge.questionbank.QuestionContentLookup;
import com.lean.techgauge.questionbank.QuestionVersionContent;
import com.lean.techgauge.template.InterviewTemplateContent;
import com.lean.techgauge.template.InterviewTemplateLookup;
import com.lean.techgauge.user.ApplicationRole;
import com.lean.techgauge.user.UserAccountLookup;
import com.lean.techgauge.user.UserAccountReference;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.IntStream;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Interviews, for HR.
 *
 * <p>Rules: an interview is created as a draft for an application that is NEW or IN_PROCESS, from an active
 * template of the application's role. It copies the template's competencies and questions (the content of the exact
 * question versions the template names) in the same transaction, and never changes the copy. Only drafts and
 * scheduled interviews can be edited. A scheduled interview has a time and at least one interviewer; a time that is
 * set or changed must be in the future. Interviewers are active users with the INTERVIEWER role, at most five, each
 * once. Every change checks and increments the interview's version. Creating an interview never changes the
 * application's status. Scheduling and starting need the application to be NEW or IN_PROCESS; rescheduling and
 * changing the interviewers do not, so HR can keep arranging an interview while the application is on hold.
 * An application can have several interviews, also from the same template. Hiring managers, who read the interview's
 * report, can be changed in any status but cancelled: active users with the HIRING_MANAGER role, at most five, each
 * once (RPT P4). Every change is audited by the acting user (AUD A6); an update that changes nothing is not.
 */
@Service
@Transactional(readOnly = true)
class InterviewService {

    private static final String DEFAULT_SORT = "scheduledAt";
    private static final Set<String> SORTABLE_FIELDS = Set.of(DEFAULT_SORT, "createdAt", "updatedAt");

    private static final Comparator<InterviewerResponse> BY_NAME = Comparator
            .comparing(InterviewerResponse::lastName, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(InterviewerResponse::firstName, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(InterviewerResponse::id);

    private static final Comparator<HiringManagerResponse> HIRING_MANAGERS_BY_NAME = Comparator
            .comparing(HiringManagerResponse::lastName, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(HiringManagerResponse::firstName, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(HiringManagerResponse::id);

    private final InterviewRepository repository;
    private final InterviewQuestionSummaryRepository questionSummaries;
    private final CandidateLookup candidates;
    private final InterviewTemplateLookup templates;
    private final QuestionContentLookup questionContents;
    private final CompetencyLookup competencies;
    private final EngineeringRoleLookup roles;
    private final UserAccountLookup users;
    private final AuditTrail audit;

    InterviewService(InterviewRepository repository, InterviewQuestionSummaryRepository questionSummaries,
            CandidateLookup candidates, InterviewTemplateLookup templates, QuestionContentLookup questionContents,
            CompetencyLookup competencies, EngineeringRoleLookup roles, UserAccountLookup users,
            AuditTrail audit) {
        this.repository = repository;
        this.questionSummaries = questionSummaries;
        this.candidates = candidates;
        this.templates = templates;
        this.questionContents = questionContents;
        this.competencies = competencies;
        this.roles = roles;
        this.users = users;
        this.audit = audit;
    }

    public PageResponse<InterviewSummaryResponse> list(InterviewStatus status, Long candidateId,
            Long interviewerUserId, Instant from, Instant to, PageQuery pageQuery) {
        if (from != null && to != null && !from.isBefore(to)) {
            throw new InvalidFieldException("to", "must be after from");
        }
        Page<Interview> page = repository.search(status, candidateId, interviewerUserId, from, to,
                withoutTimeLast(pageQuery.toPageable(SORTABLE_FIELDS, DEFAULT_SORT)));
        References references = references(page.getContent());
        return PageResponse.from(page.map(interview -> new InterviewSummaryResponse(interview.getId(),
                references.candidate(interview), interview.getCandidateApplicationId(), references.role(interview),
                interview.getTemplateId(), interview.getTemplateName(), interview.getScheduledAt(),
                interview.getDurationMinutes(), interview.getStatus(), references.interviewers(interview),
                interview.getVersion(), interview.getCreatedAt(), interview.getUpdatedAt())));
    }

    public InterviewResponse get(Long id) {
        return toResponse(find(id));
    }

    /** Interviews without a time come last in both directions; PostgreSQL would put them first when descending. */
    private static Pageable withoutTimeLast(Pageable pageable) {
        Sort sort = Sort.by(pageable.getSort().stream()
                .map(order -> order.getProperty().equals(DEFAULT_SORT) ? order.nullsLast() : order)
                .toList());
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort);
    }

    /** The active users who can be assigned, by name. */
    public List<InterviewerOptionResponse> interviewerOptions() {
        return users.findActiveWithRole(ApplicationRole.INTERVIEWER).stream()
                .map(user -> new InterviewerOptionResponse(user.id(), user.firstName(), user.lastName(),
                        user.email()))
                .toList();
    }

    /** The active templates of the application's role, by name. */
    public List<TemplateOptionResponse> templateOptions(Long applicationId) {
        CandidateApplicationReference application = candidates.findApplication(applicationId).orElseThrow(
                () -> new InvalidFieldException("applicationId", "does not refer to an existing application"));
        return templates.findActiveByRole(application.engineeringRoleId()).stream()
                .map(template -> new TemplateOptionResponse(template.id(), template.name(),
                        template.durationMinutes(), template.version()))
                .toList();
    }

    /**
     * The application and the template are locked until the interview is committed, so that neither changes between
     * the checks and the copy.
     */
    @Transactional
    public InterviewResponse create(CreateInterviewRequest request, Long actorId) {
        CandidateApplicationReference application = candidates.lockApplication(request.candidateApplicationId())
                .orElseThrow(() -> new InvalidFieldException("candidateApplicationId",
                        "does not refer to an existing application"));
        requireInProgress(application);
        InterviewTemplateContent template = requireUsableTemplate(request.interviewTemplateId(), application);
        List<Long> interviewerIds = request.interviewerIds() == null ? List.of() : request.interviewerIds();
        requireAssignable("interviewerIds", ApplicationRole.INTERVIEWER, interviewerIds, Set.of());
        if (request.scheduledAt() != null) {
            requireFuture(request.scheduledAt());
        }
        int duration = request.durationMinutes() != null
                ? request.durationMinutes()
                : template.template().durationMinutes();
        Interview interview = new Interview(snapshot(application, template), request.scheduledAt(), duration,
                interviewerIds);
        InterviewResponse created = save(interview);
        audit.record(actorId, AuditAction.INTERVIEW_CREATED, created.id(), AuditDetails.create()
                .with("candidateApplicationId", application.id())
                .with("interviewTemplateId", template.template().id())
                .withAll("interviewerIds", interviewerIds));
        return created;
    }

    @Transactional
    public InterviewResponse update(Long id, UpdateInterviewRequest request, Long actorId) {
        Interview interview = findEditable(id, request.version());
        // As the database stores it, to the microsecond, so that the same time sent again changes nothing
        Instant scheduledAt = request.scheduledAt() == null ? null
                : request.scheduledAt().truncatedTo(ChronoUnit.MICROS);
        if (scheduledAt == null && interview.getStatus() == InterviewStatus.SCHEDULED) {
            throw new InvalidFieldException("scheduledAt", "is required for a scheduled interview");
        }
        if (scheduledAt != null && !scheduledAt.equals(interview.getScheduledAt())) {
            requireFuture(scheduledAt);
        }
        AuditDetails changes = AuditDetails.create()
                .compare("scheduledAt", interview.getScheduledAt(), scheduledAt)
                .compare("durationMinutes", interview.getDurationMinutes(), request.durationMinutes());
        interview.reschedule(scheduledAt, request.durationMinutes());
        InterviewResponse saved = save(interview);
        if (changes.hasChanges()) {
            audit.record(actorId, AuditAction.INTERVIEW_UPDATED, id, changes);
        }
        return saved;
    }

    /** The active users who can be assigned as hiring managers, by name. */
    public List<HiringManagerOptionResponse> hiringManagerOptions() {
        return users.findActiveWithRole(ApplicationRole.HIRING_MANAGER).stream()
                .map(user -> new HiringManagerOptionResponse(user.id(), user.firstName(), user.lastName(),
                        user.email()))
                .toList();
    }

    @Transactional
    public InterviewResponse replaceHiringManagers(Long id, ReplaceHiringManagersRequest request, Long actorId) {
        Interview interview = findForUpdate(id, request.version());
        if (interview.getStatus() == InterviewStatus.CANCELLED) {
            throw new ConflictException("The hiring managers of a cancelled interview cannot be changed.");
        }
        requireAssignable("hiringManagerIds", ApplicationRole.HIRING_MANAGER, request.hiringManagerIds(),
                interview.getHiringManagerIds());
        Set<Long> before = Set.copyOf(interview.getHiringManagerIds());
        interview.replaceHiringManagers(request.hiringManagerIds());
        InterviewResponse saved = save(interview);
        recordReplaced(actorId, AuditAction.HIRING_MANAGERS_CHANGED, id, before, request.hiringManagerIds());
        return saved;
    }

    @Transactional
    public InterviewResponse replaceInterviewers(Long id, ReplaceInterviewersRequest request, Long actorId) {
        Interview interview = findEditable(id, request.version());
        if (request.interviewerIds().isEmpty() && interview.getStatus() == InterviewStatus.SCHEDULED) {
            throw new InvalidFieldException("interviewerIds", "must not be empty for a scheduled interview");
        }
        requireAssignable("interviewerIds", ApplicationRole.INTERVIEWER, request.interviewerIds(),
                interview.getInterviewerIds());
        Set<Long> before = Set.copyOf(interview.getInterviewerIds());
        interview.replaceInterviewers(request.interviewerIds());
        InterviewResponse saved = save(interview);
        recordReplaced(actorId, AuditAction.INTERVIEWERS_CHANGED, id, before, request.interviewerIds());
        return saved;
    }

    /** Setting the current status again succeeds without changing the interview. */
    @Transactional
    public InterviewResponse changeStatus(Long id, ChangeInterviewStatusRequest request, Long actorId) {
        Interview interview = findForUpdate(id, request.version());
        InterviewStatus target = request.status();
        if (interview.getStatus() == target) {
            return toResponse(interview);
        }
        if (!interview.getStatus().canChangeTo(target)) {
            throw new ConflictException("An interview cannot change from %s to %s."
                    .formatted(interview.getStatus(), target));
        }
        if (target == InterviewStatus.SCHEDULED) {
            requireReadyToSchedule(interview);
        }
        if (target == InterviewStatus.SCHEDULED || target == InterviewStatus.IN_PROGRESS) {
            CandidateApplicationReference application = candidates
                    .lockApplication(interview.getCandidateApplicationId())
                    .orElseThrow(() -> new IllegalStateException("Interview %d has no application".formatted(id)));
            requireInProgress(application);
        }
        InterviewStatus before = interview.getStatus();
        interview.setStatus(target);
        InterviewResponse saved = save(interview);
        audit.record(actorId, AuditAction.INTERVIEW_STATUS_CHANGED, id, AuditDetails.create().fromTo(before, target));
        return saved;
    }

    /** Audits a new list of interviewers or hiring managers, unless it holds the same users. */
    private void recordReplaced(Long actorId, AuditAction action, Long id, Set<Long> before, List<Long> after) {
        if (!before.equals(Set.copyOf(after))) {
            audit.record(actorId, action, id, AuditDetails.create().addedRemoved(before, after));
        }
    }

    private static void requireInProgress(CandidateApplicationReference application) {
        if (!application.inProgress()) {
            throw new ConflictException("The application is on hold or closed. Interviews are only for applications "
                    + "that are new or in process.");
        }
    }

    private InterviewTemplateContent requireUsableTemplate(Long templateId,
            CandidateApplicationReference application) {
        InterviewTemplateContent template = templates.lockForInterview(templateId).orElseThrow(
                () -> new InvalidFieldException("interviewTemplateId", "does not refer to an existing template"));
        if (!template.active()) {
            throw new InvalidFieldException("interviewTemplateId", "refers to a template that is not active");
        }
        if (!template.template().engineeringRoleId().equals(application.engineeringRoleId())) {
            throw new InvalidFieldException("interviewTemplateId",
                    "refers to a template for another engineering role than the application's");
        }
        return template;
    }

    /**
     * Newly assigned users must be active and have the role; users in {@code alreadyAssigned} are kept as they are.
     * {@code field} names the request's list in the errors.
     */
    private void requireAssignable(String field, ApplicationRole role, List<Long> userIds,
            Set<Long> alreadyAssigned) {
        if (new HashSet<>(userIds).size() != userIds.size()) {
            throw new InvalidFieldException(field, "must not contain the same user twice");
        }
        Map<Long, UserAccountReference> found = users.findAll(userIds);
        List<InvalidFieldException.Violation> violations = new ArrayList<>();
        for (int index = 0; index < userIds.size(); index++) {
            Long userId = userIds.get(index);
            UserAccountReference user = found.get(userId);
            String item = "%s[%d]".formatted(field, index);
            if (user == null) {
                violations.add(new InvalidFieldException.Violation(item, "does not refer to an existing user"));
            } else if (!alreadyAssigned.contains(userId) && !hasActiveRole(user, role)) {
                violations.add(new InvalidFieldException.Violation(item,
                        "must refer to an active user with the %s role".formatted(role)));
            }
        }
        if (!violations.isEmpty()) {
            throw new InvalidFieldException(violations);
        }
    }

    private void requireReadyToSchedule(Interview interview) {
        if (interview.getScheduledAt() == null || !interview.getScheduledAt().isAfter(Instant.now())) {
            throw new ConflictException("An interview needs a time in the future to be scheduled.");
        }
        Set<Long> interviewerIds = interview.getInterviewerIds();
        if (interviewerIds.isEmpty()) {
            throw new ConflictException("An interview needs at least one interviewer to be scheduled.");
        }
        Map<Long, UserAccountReference> found = users.findAll(interviewerIds);
        if (!interviewerIds.stream().allMatch(userId -> found.containsKey(userId)
                && isAvailable(found.get(userId)))) {
            throw new ConflictException("Every interviewer must be an active user with the INTERVIEWER role. "
                    + "Replace the interviewers who are not.");
        }
    }

    private static void requireFuture(Instant scheduledAt) {
        if (!scheduledAt.isAfter(Instant.now())) {
            throw new InvalidFieldException("scheduledAt", "must be in the future");
        }
    }

    private static boolean isAvailable(UserAccountReference user) {
        return hasActiveRole(user, ApplicationRole.INTERVIEWER);
    }

    private static boolean hasActiveRole(UserAccountReference user, ApplicationRole role) {
        return user.active() && user.roles().contains(role);
    }

    /**
     * The copy of the template. The questions keep the content of the version the template names, with the
     * question's current metadata. A question whose competency has moved out of the template's competencies cannot
     * be copied: the template must be updated first.
     */
    private Interview.Snapshot snapshot(CandidateApplicationReference application,
            InterviewTemplateContent template) {
        List<InterviewTemplateContent.Competency> templateCompetencies = template.competencies();
        Map<Long, CompetencyReference> foundCompetencies = competencies.findAll(templateCompetencies.stream()
                .map(InterviewTemplateContent.Competency::competencyId)
                .toList());
        List<InterviewCompetency> copiedCompetencies = IntStream.range(0, templateCompetencies.size())
                .mapToObj(index -> {
                    InterviewTemplateContent.Competency competency = templateCompetencies.get(index);
                    CompetencyReference reference = required(foundCompetencies, competency.competencyId());
                    return new InterviewCompetency(reference.id(), reference.name(), reference.category(),
                            competency.weight(), competency.mandatory(), competency.minimumScore(), index);
                })
                .toList();

        List<InterviewTemplateContent.Question> templateQuestions = template.questions();
        Map<Long, QuestionVersionContent> contents = questionContents.findContents(templateQuestions.stream()
                .map(InterviewTemplateContent.Question::questionVersionId)
                .toList());
        Set<Long> competencyIds = foundCompetencies.keySet();
        List<InterviewQuestion> copiedQuestions = IntStream.range(0, templateQuestions.size())
                .mapToObj(index -> {
                    InterviewTemplateContent.Question question = templateQuestions.get(index);
                    QuestionVersionContent content = required(contents, question.questionVersionId());
                    if (!competencyIds.contains(content.competencyId())) {
                        throw new ConflictException("A question of the template no longer belongs to one of its "
                                + "competencies. A technical administrator must update the template first.");
                    }
                    return new InterviewQuestion(content, question.allocatedDurationMinutes(), index);
                })
                .toList();

        return new Interview.Snapshot(application.candidateId(), application.id(), application.engineeringRoleId(),
                template.template().id(), template.template().name(), template.template().version(),
                copiedCompetencies, copiedQuestions);
    }

    /** The database's foreign keys guarantee the references; a missing one means the data is damaged. */
    private static <T> T required(Map<Long, T> found, Long id) {
        T value = found.get(id);
        if (value == null) {
            throw new IllegalStateException("Missing referenced record " + id);
        }
        return value;
    }

    private Interview find(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Interview", id));
    }

    /** Rejects edits based on outdated data; changes made after this check are caught by the entity's version. */
    private Interview findForUpdate(Long id, Long expectedVersion) {
        Interview interview = find(id);
        if (!interview.getVersion().equals(expectedVersion)) {
            throw ConflictException.staleVersion();
        }
        return interview;
    }

    private Interview findEditable(Long id, Long expectedVersion) {
        Interview interview = findForUpdate(id, expectedVersion);
        if (!interview.getStatus().isEditable()) {
            throw new ConflictException("Only draft and scheduled interviews can be changed.");
        }
        return interview;
    }

    /** Flushes so that the response contains the new version and the new interview's ID. */
    private InterviewResponse save(Interview interview) {
        return toResponse(repository.saveAndFlush(interview));
    }

    private InterviewResponse toResponse(Interview interview) {
        References references = referencesWithHiringManagers(interview);
        return new InterviewResponse(interview.getId(), references.candidate(interview),
                interview.getCandidateApplicationId(), references.role(interview), interview.getTemplateId(),
                interview.getTemplateName(), interview.getTemplateVersion(), interview.getScheduledAt(),
                interview.getDurationMinutes(), interview.getStatus(), references.interviewers(interview),
                references.hiringManagers(interview),
                interview.getCompetencies().stream()
                        .map(competency -> new InterviewCompetencyResponse(competency.getCompetencyId(),
                                competency.getCompetencyName(), competency.getCompetencyCategory(),
                                competency.getWeight(), competency.isMandatory(), competency.getMinimumScore()))
                        .toList(),
                questionSummaries.findByInterviewIdOrderByDisplayOrder(interview.getId()).stream()
                        .map(InterviewQuestionSummary::toResponse)
                        .toList(),
                interview.getVersion(), interview.getCreatedAt(), interview.getUpdatedAt());
    }

    /**
     * Loads the candidates, roles and users of several interviews with one query each. The list leaves the hiring
     * managers out: it never shows them, and their collections stay unloaded.
     */
    private References references(Collection<Interview> interviews) {
        return references(interviews, interviews.stream()
                .flatMap(interview -> interview.getInterviewerIds().stream())
                .toList());
    }

    /** For one interview: its interviewers and hiring managers, in the same query. */
    private References referencesWithHiringManagers(Interview interview) {
        Set<Long> userIds = new HashSet<>(interview.getInterviewerIds());
        userIds.addAll(interview.getHiringManagerIds());
        return references(List.of(interview), userIds);
    }

    private References references(Collection<Interview> interviews, Collection<Long> userIds) {
        return new References(
                candidates.findAll(interviews.stream().map(Interview::getCandidateId).toList()),
                roles.findAll(interviews.stream().map(Interview::getEngineeringRoleId).toList()),
                users.findAll(userIds));
    }

    private record References(
            Map<Long, CandidateReference> candidates,
            Map<Long, EngineeringRoleReference> roles,
            Map<Long, UserAccountReference> users) {

        CandidateReference candidate(Interview interview) {
            return Objects.requireNonNull(candidates.get(interview.getCandidateId()));
        }

        EngineeringRoleReference role(Interview interview) {
            return Objects.requireNonNull(roles.get(interview.getEngineeringRoleId()));
        }

        List<InterviewerResponse> interviewers(Interview interview) {
            return interview.getInterviewerIds().stream()
                    .map(userId -> {
                        UserAccountReference user = Objects.requireNonNull(users.get(userId));
                        return new InterviewerResponse(user.id(), user.firstName(), user.lastName(), user.email(),
                                isAvailable(user));
                    })
                    .sorted(BY_NAME)
                    .toList();
        }

        List<HiringManagerResponse> hiringManagers(Interview interview) {
            return interview.getHiringManagerIds().stream()
                    .map(userId -> {
                        UserAccountReference user = Objects.requireNonNull(users.get(userId));
                        return new HiringManagerResponse(user.id(), user.firstName(), user.lastName(), user.email(),
                                hasActiveRole(user, ApplicationRole.HIRING_MANAGER));
                    })
                    .sorted(HIRING_MANAGERS_BY_NAME)
                    .toList();
        }
    }
}
