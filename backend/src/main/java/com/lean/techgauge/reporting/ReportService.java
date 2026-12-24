package com.lean.techgauge.reporting;

import com.lean.techgauge.candidate.CandidateLookup;
import com.lean.techgauge.candidate.CandidateReference;
import com.lean.techgauge.common.ConflictException;
import com.lean.techgauge.common.PageQuery;
import com.lean.techgauge.common.PageResponse;
import com.lean.techgauge.common.ResourceNotFoundException;
import com.lean.techgauge.engineeringrole.EngineeringRoleLookup;
import com.lean.techgauge.engineeringrole.EngineeringRoleReference;
import com.lean.techgauge.evaluation.EvaluationResultsLookup;
import com.lean.techgauge.evaluation.EvaluationResultsResponse;
import com.lean.techgauge.evaluation.QuestionAssessmentResponse;
import com.lean.techgauge.evaluation.SubmittedEvaluationResponse;
import com.lean.techgauge.interview.InterviewLookup;
import com.lean.techgauge.interview.InterviewQuestionTitle;
import com.lean.techgauge.interview.ReportedInterviewReference;
import com.lean.techgauge.seniority.SeniorityLevelLookup;
import com.lean.techgauge.seniority.SeniorityLevelReference;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Interview reports, for HR and hiring managers (RPT P1-P7).
 *
 * <p>Rules: HR reads the report of any interview; a hiring manager only of the interviews they are assigned to, and
 * any other interview is not found for them, so that its existence is not revealed. A report exists only for a
 * completed interview; for another status the caller who may see the interview gets a conflict. The report is
 * assembled on every read: the evaluation module calculates the results as for HR's view, nothing is calculated or
 * stored here. It leaves out the question notes and every question's content.
 */
@Service
@Transactional(readOnly = true)
class ReportService {

    private static final String DEFAULT_SORT = "scheduledAt";

    private final InterviewLookup interviews;
    private final EvaluationResultsLookup results;
    private final CandidateLookup candidates;
    private final EngineeringRoleLookup roles;
    private final SeniorityLevelLookup seniorityLevels;
    private final HiringDecisionService decisions;

    ReportService(InterviewLookup interviews, EvaluationResultsLookup results, CandidateLookup candidates,
            EngineeringRoleLookup roles, SeniorityLevelLookup seniorityLevels, HiringDecisionService decisions) {
        this.interviews = interviews;
        this.results = results;
        this.candidates = candidates;
        this.roles = roles;
        this.seniorityLevels = seniorityLevels;
        this.decisions = decisions;
    }

    /**
     * @param hr whether the caller has the HR role
     * @param hiringManager whether the caller has the hiring manager role; at least one of the two is true
     */
    public InterviewReportResponse report(Long interviewId, Long callerId, boolean hr, boolean hiringManager) {
        boolean assigned = hiringManager && interviews.isHiringManager(interviewId, callerId);
        ReportedInterviewReference interview = interviews.findReported(interviewId)
                .filter(found -> hr || assigned)
                .orElseThrow(() -> new ResourceNotFoundException("Interview", interviewId));
        if (!interview.completed()) {
            throw new ConflictException("The report is available once the interview is completed.");
        }
        EvaluationResultsResponse calculated = results.resultsWithoutNotes(interviewId);
        List<InterviewQuestionTitle> titles = interviews.findQuestionTitles(interviewId);
        Names names = names(List.of(interview));
        HiringDecisionResponse decision = decisions.find(interviewId).orElse(null);
        return new InterviewReportResponse(interview.id(), names.candidate(interview), names.role(interview),
                interview.templateName(), interview.templateVersion(), interview.scheduledAt(),
                interview.durationMinutes(), calculated.complete(), calculated.interviewers(),
                calculated.competencies(), calculated.overallScore(), calculated.mandatoryThresholdsMet(),
                calculated.evaluations().stream().map(evaluation -> toReport(evaluation, titles)).toList(),
                decision, assigned && decision == null);
    }

    /** The completed interviews the hiring manager is assigned to; by time, newest first unless asked otherwise. */
    public PageResponse<ReportSummaryResponse> reportsOf(Long hiringManagerId, PageQuery pageQuery) {
        Page<ReportedInterviewReference> page = interviews.findCompletedForHiringManager(hiringManagerId,
                pageQuery.toPageable(Set.of(DEFAULT_SORT), DEFAULT_SORT));
        List<Long> ids = page.getContent().stream().map(ReportedInterviewReference::id).toList();
        Map<Long, Integer> submitted = results.submittedCounts(ids);
        Map<Long, HiringDecisionChoice> decided = decisions.findChoices(ids);
        Names names = names(page.getContent());
        return PageResponse.from(page.map(interview -> new ReportSummaryResponse(interview.id(),
                names.candidate(interview), names.role(interview), interview.templateName(),
                interview.scheduledAt(), interview.interviewerIds().size(),
                submitted.getOrDefault(interview.id(), 0), decided.get(interview.id()))));
    }

    private static ReportEvaluationResponse toReport(SubmittedEvaluationResponse evaluation,
            List<InterviewQuestionTitle> titles) {
        Map<Long, QuestionAssessmentResponse> marks = new HashMap<>();
        evaluation.questions().forEach(mark -> marks.put(mark.questionId(), mark));
        List<ReportQuestionScoreResponse> questions = new ArrayList<>();
        for (int index = 0; index < titles.size(); index++) {
            InterviewQuestionTitle question = titles.get(index);
            QuestionAssessmentResponse mark = marks.get(question.questionId());
            questions.add(new ReportQuestionScoreResponse(question.questionId(), index + 1, question.title(),
                    mark == null ? null : mark.score(), mark != null && mark.notAsked()));
        }
        return new ReportEvaluationResponse(evaluation.id(), evaluation.interviewer(), evaluation.recommendation(),
                evaluation.generalFeedback(), evaluation.strengths(), evaluation.weaknesses(), evaluation.scores(),
                questions, evaluation.overallScore(), evaluation.submittedAt());
    }

    /** The candidates, roles and seniority levels of several interviews, with one query each. */
    private Names names(Collection<ReportedInterviewReference> reported) {
        Map<Long, CandidateReference> foundCandidates = candidates.findAll(reported.stream()
                .map(ReportedInterviewReference::candidateId).toList());
        Map<Long, EngineeringRoleReference> foundRoles = roles.findAll(reported.stream()
                .map(ReportedInterviewReference::engineeringRoleId).toList());
        Map<Long, SeniorityLevelReference> foundLevels = seniorityLevels.findAll(foundRoles.values().stream()
                .map(EngineeringRoleReference::seniorityLevelId).toList());
        return new Names(foundCandidates, foundRoles, foundLevels);
    }

    private record Names(
            Map<Long, CandidateReference> candidates,
            Map<Long, EngineeringRoleReference> roles,
            Map<Long, SeniorityLevelReference> levels) {

        CandidateReference candidate(ReportedInterviewReference interview) {
            return Objects.requireNonNull(candidates.get(interview.candidateId()));
        }

        ReportedRoleResponse role(ReportedInterviewReference interview) {
            EngineeringRoleReference role = Objects.requireNonNull(roles.get(interview.engineeringRoleId()));
            return new ReportedRoleResponse(role.id(), role.name(),
                    Objects.requireNonNull(levels.get(role.seniorityLevelId())).name());
        }
    }
}
