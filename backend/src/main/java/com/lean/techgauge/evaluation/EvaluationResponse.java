package com.lean.techgauge.evaluation;

import java.time.Instant;
import java.util.List;

/**
 * The caller's own evaluation. {@link #toString()} leaves the texts out, so that they never reach a log.
 *
 * <p> {@code scores} has one entry per competency of the interview, in the interview's
 * order; {@code submittedAt} is null for a draft.
 */
record EvaluationResponse(
        Long id,
        Long interviewId,
        EvaluationStatus status,
        Recommendation recommendation,
        String generalFeedback,
        String strengths,
        String weaknesses,
        List<EvaluationScoreResponse> scores,
        Instant submittedAt,
        Long version,
        Instant createdAt,
        Instant updatedAt) {

    @Override
    public String toString() {
        return "EvaluationResponse[id=%d, interviewId=%d, status=%s, version=%d, texts omitted]"
                .formatted(id, interviewId, status, version);
    }
}
