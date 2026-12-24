package com.lean.techgauge.evaluation;

import java.math.BigDecimal;
import java.util.List;

/**
 * One competency of the interview, with its copied weight and threshold and the submitted scores.
 *
 * @param combinedScore the mean of the submitted scores, two decimals; null without any
 * @param interviewersDisagree two submitted scores are 2 or more apart
 * @param thresholdMet whether the combined score reaches the minimum, checked on the exact mean (a mean just under the
 *     minimum is not met even when it rounds to it); null when there is no threshold or no score
 * @param interviewersBelowMinimum who scored under the minimum, even when the combined score reaches it
 */
public record CompetencyResultResponse(
        Long competencyId,
        String name,
        int weight,
        boolean mandatory,
        Integer minimumScore,
        List<InterviewerScoreResponse> scores,
        BigDecimal combinedScore,
        boolean interviewersDisagree,
        Boolean thresholdMet,
        List<Long> interviewersBelowMinimum) {

    public record InterviewerScoreResponse(Long interviewerId, BigDecimal score) {
    }
}
