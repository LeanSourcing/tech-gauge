package com.lean.techgauge.interview;

import com.lean.techgauge.audit.AuditAction;
import com.lean.techgauge.audit.AuditTrail;
import com.lean.techgauge.candidate.CandidateLookup;
import com.lean.techgauge.candidate.CandidateReference;
import com.lean.techgauge.common.InvalidFieldException;
import com.lean.techgauge.common.PageQuery;
import com.lean.techgauge.common.PageResponse;
import com.lean.techgauge.common.ResourceNotFoundException;
import com.lean.techgauge.engineeringrole.EngineeringRoleLookup;
import com.lean.techgauge.engineeringrole.EngineeringRoleReference;
import com.lean.techgauge.user.UserAccountLookup;
import com.lean.techgauge.user.UserAccountReference;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Interviews, for their assigned interviewers. Read-only.
 *
 * <p>Rules: an interviewer sees only the interviews they are assigned to, once scheduled (scheduled, in progress or
 * completed; not drafts or cancelled interviews). Any other interview is reported as not found, so that its existence
 * is not revealed. Removing an interviewer from an interview ends their access at once. Of the candidate, only the
 * name is shown.
 */
@Service
@Transactional(readOnly = true)
class InterviewerWorkspaceService {

    private static final String DEFAULT_SORT = "scheduledAt";
    private static final Set<String> SORTABLE_FIELDS = Set.of(DEFAULT_SORT, "updatedAt");

    private static final Comparator<InterviewerNameResponse> BY_NAME = Comparator
            .comparing(InterviewerNameResponse::lastName, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(InterviewerNameResponse::firstName, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(InterviewerNameResponse::id);

    private final InterviewRepository repository;
    private final CandidateLookup candidates;
    private final EngineeringRoleLookup roles;
    private final UserAccountLookup users;
    private final AuditTrail audit;

    InterviewerWorkspaceService(InterviewRepository repository, CandidateLookup candidates,
            EngineeringRoleLookup roles, UserAccountLookup users, AuditTrail audit) {
        this.repository = repository;
        this.candidates = candidates;
        this.roles = roles;
        this.users = users;
        this.audit = audit;
    }

    /**
     * Without a status, all visible statuses; a status interviewers never see is refused. Every visible interview
     * has a time, so sorting by it needs no rule for missing times.
     */
    public PageResponse<AssignedInterviewResponse> assignedTo(Long userId, InterviewStatus status,
            PageQuery pageQuery) {
        if (status != null && !InterviewStatus.VISIBLE_TO_INTERVIEWERS.contains(status)) {
            throw new InvalidFieldException("status", "must be one of [COMPLETED, IN_PROGRESS, SCHEDULED]");
        }
        Set<InterviewStatus> statuses = status == null ? InterviewStatus.VISIBLE_TO_INTERVIEWERS : Set.of(status);
        Page<Interview> page = repository.findAssignedPage(userId, statuses,
                pageQuery.toPageable(SORTABLE_FIELDS, DEFAULT_SORT));
        References references = references(page.getContent());
        return PageResponse.from(page.map(interview -> new AssignedInterviewResponse(interview.getId(),
                references.candidate(interview), references.role(interview), interview.getTemplateName(),
                interview.getScheduledAt(), interview.getDurationMinutes(), interview.getStatus(),
                references.interviewers(interview))));
    }

    /**
     * Records that the interviewer opened the workspace, which shows the expected answers and rubrics (AUD-02, B7): who
     * and which interview, not the content. Writing the entry needs a transaction that is not read only.
     */
    @Transactional
    public InterviewWorkspaceResponse workspace(Long userId, Long interviewId) {
        Interview interview = repository
                .findAssignedById(interviewId, userId, InterviewStatus.VISIBLE_TO_INTERVIEWERS)
                .orElseThrow(() -> new ResourceNotFoundException("Interview", interviewId));
        References references = references(List.of(interview));
        audit.record(userId, AuditAction.INTERVIEW_WORKSPACE_VIEWED, interviewId);
        return new InterviewWorkspaceResponse(interview.getId(), references.candidate(interview),
                references.role(interview), interview.getTemplateName(), interview.getTemplateVersion(),
                interview.getScheduledAt(), interview.getDurationMinutes(), interview.getStatus(),
                references.interviewers(interview),
                interview.getCompetencies().stream()
                        .map(competency -> new InterviewCompetencyResponse(competency.getCompetencyId(),
                                competency.getCompetencyName(), competency.getCompetencyCategory(),
                                competency.getWeight(), competency.isMandatory(), competency.getMinimumScore()))
                        .toList(),
                interview.getQuestions().stream().map(WorkspaceQuestionResponse::from).toList());
    }

    /** Loads the candidates, roles and users of several interviews with one query each. */
    private References references(Collection<Interview> interviews) {
        return new References(
                candidates.findAll(interviews.stream().map(Interview::getCandidateId).toList()),
                roles.findAll(interviews.stream().map(Interview::getEngineeringRoleId).toList()),
                users.findAll(interviews.stream().flatMap(interview -> interview.getInterviewerIds().stream())
                        .toList()));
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

        List<InterviewerNameResponse> interviewers(Interview interview) {
            return interview.getInterviewerIds().stream()
                    .map(userId -> {
                        UserAccountReference user = Objects.requireNonNull(users.get(userId));
                        return new InterviewerNameResponse(user.id(), user.firstName(), user.lastName());
                    })
                    .sorted(BY_NAME)
                    .toList();
        }
    }
}
