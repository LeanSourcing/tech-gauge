package com.lean.techgauge.evaluation;

import java.math.BigDecimal;
import java.util.List;

/**
 * An interview's evaluations for HR: every assigned interviewer with their progress, the submitted evaluations, and
 * the results calculated from them. While some interviewers have not submitted, {@code complete} is false and the
 * results are provisional. The overall score and the thresholds are separate results; neither is a hiring decision.
 *
 * @param overallScore from the combined competency scores, two decimals; null without a submitted evaluation
 * @param mandatoryThresholdsMet false when any mandatory competency's threshold is not met; null without a submitted
 *     evaluation
 */
public record EvaluationResultsResponse(
        Long interviewId,
        boolean complete,
        List<InterviewerProgressResponse> interviewers,
        List<SubmittedEvaluationResponse> evaluations,
        List<CompetencyResultResponse> competencies,
        BigDecimal overallScore,
        Boolean mandatoryThresholdsMet) {
}
