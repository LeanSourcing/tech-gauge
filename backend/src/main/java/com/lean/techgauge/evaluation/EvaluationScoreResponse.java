package com.lean.techgauge.evaluation;

/**
 * One competency of the interview, with the score and evidence entered so far (null when none). {@link #toString()}
 * leaves the evidence out, so that it never reaches a log.
 */
record EvaluationScoreResponse(Long competencyId, Integer score, String evidence) {

    @Override
    public String toString() {
        return "EvaluationScoreResponse[competencyId=%d, score=%d, evidence omitted]".formatted(competencyId, score);
    }
}
