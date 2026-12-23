package com.lean.techgauge.evaluation;

import com.lean.techgauge.common.TextRules;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * The score and evidence of one of the interview's competencies; either can be left out in a draft. A score is
 * entered only for a competency without questions in the interview; the others are calculated from their
 * questions. Blank evidence is stored as none. {@link #toString()} leaves the evidence out, so that it never reaches
 * a log.
 */
record EvaluationScoreRequest(
        @NotNull
        Long competencyId,

        @Min(EvaluationRules.MIN_SCORE)
        @Max(EvaluationRules.MAX_SCORE)
        Integer score,

        @Size(max = EvaluationRules.EVIDENCE_MAX_LENGTH)
        @Pattern(regexp = TextRules.MULTI_LINE, message = TextRules.MULTI_LINE_MESSAGE)
        String evidence) {

    @Override
    public String toString() {
        return "EvaluationScoreRequest[competencyId=%d, score=%d, evidence omitted]".formatted(competencyId, score);
    }
}
