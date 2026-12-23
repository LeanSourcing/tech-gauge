package com.lean.techgauge.evaluation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * A submitted evaluation in full, with the interviewer's own overall score. {@code scores} follows the interview's
 * competency order and {@code questions} its question order; the competency scores are those stored at submission.
 * {@link #toString()} leaves the texts out, so that they never reach a log.
 */
record SubmittedEvaluationResponse(
        Long id,
        EvaluatorResponse interviewer,
        Recommendation recommendation,
        String generalFeedback,
        String strengths,
        String weaknesses,
        List<EvaluationScoreResponse> scores,
        List<QuestionAssessmentResponse> questions,
        BigDecimal overallScore,
        Instant submittedAt) {

    @Override
    public String toString() {
        return "SubmittedEvaluationResponse[id=%d, interviewer=%d, recommendation=%s, texts omitted]"
                .formatted(id, interviewer.id(), recommendation);
    }
}
