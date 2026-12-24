package com.lean.techgauge.reporting;

import com.lean.techgauge.evaluation.EvaluationScoreResponse;
import com.lean.techgauge.evaluation.EvaluatorResponse;
import com.lean.techgauge.evaluation.Recommendation;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** One submitted evaluation in the report (RPT P1): everything HR sees, without the question notes (P2). */
record ReportEvaluationResponse(
        Long id,
        EvaluatorResponse interviewer,
        Recommendation recommendation,
        String generalFeedback,
        String strengths,
        String weaknesses,
        List<EvaluationScoreResponse> scores,
        List<ReportQuestionScoreResponse> questions,
        BigDecimal overallScore,
        Instant submittedAt) {

    @Override
    public String toString() {
        return "ReportEvaluationResponse[id=%d, interviewer=%d, recommendation=%s, texts omitted]"
                .formatted(id, interviewer.id(), recommendation);
    }
}
