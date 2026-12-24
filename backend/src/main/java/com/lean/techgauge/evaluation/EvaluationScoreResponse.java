package com.lean.techgauge.evaluation;

import java.math.BigDecimal;

/**
 * One competency of the interview, with its score (two decimals: calculated from its scored questions, or entered for
 * a competency without questions) and its evidence so far (null when none). {@link #toString()}
 * leaves the evidence out, so that it never reaches a log.
 */
public record EvaluationScoreResponse(Long competencyId, BigDecimal score, String evidence) {

    @Override
    public String toString() {
        return "EvaluationScoreResponse[competencyId=%d, score=%s, evidence omitted]".formatted(competencyId, score);
    }
}
