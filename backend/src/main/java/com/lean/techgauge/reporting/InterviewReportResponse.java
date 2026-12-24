package com.lean.techgauge.reporting;

import com.lean.techgauge.candidate.CandidateReference;
import com.lean.techgauge.evaluation.CompetencyResultResponse;
import com.lean.techgauge.evaluation.InterviewerProgressResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * The structured report of a completed interview (RPT P1), calculated on every read from the submitted evaluations
 * (P7). {@code complete} is false while an assigned interviewer has not submitted: the results are then provisional.
 * Never drafts, question notes, question texts, expected answers or rubrics, nor the candidate's contact details (P2).
 *
 * @param interviewers every assigned interviewer by name, with whether they submitted
 * @param competencies each competency's weight, threshold, individual and combined scores
 * @param hiringDecision the final human decision, or none while no hiring manager has recorded it (RPT H7)
 * @param canRecordDecision whether the caller may record the decision now: one of the interview's hiring managers,
 *        while none is recorded
 */
record InterviewReportResponse(
        Long interviewId,
        CandidateReference candidate,
        ReportedRoleResponse engineeringRole,
        String templateName,
        long templateVersion,
        Instant scheduledAt,
        int durationMinutes,
        boolean complete,
        List<InterviewerProgressResponse> interviewers,
        List<CompetencyResultResponse> competencies,
        BigDecimal overallScore,
        Boolean mandatoryThresholdsMet,
        List<ReportEvaluationResponse> evaluations,
        HiringDecisionResponse hiringDecision,
        boolean canRecordDecision) {
}
