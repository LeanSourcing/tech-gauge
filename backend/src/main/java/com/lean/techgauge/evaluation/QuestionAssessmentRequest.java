package com.lean.techgauge.evaluation;

import com.lean.techgauge.common.TextRules;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * The interviewer's mark of one of the interview's questions; every part is optional, and a question that was not
 * asked has no score. A blank note is stored as none. {@link #toString()} leaves the note out, so that it never
 * reaches a log.
 */
record QuestionAssessmentRequest(
        @NotNull
        Long questionId,
        @Min(EvaluationRules.MIN_SCORE)
        @Max(EvaluationRules.MAX_SCORE)
        Integer score,
        Boolean notAsked,
        @Size(max = EvaluationRules.NOTE_MAX_LENGTH)
        @Pattern(regexp = TextRules.MULTI_LINE, message = TextRules.MULTI_LINE_MESSAGE)
        String note) {

    boolean isNotAsked() {
        return Boolean.TRUE.equals(notAsked);
    }

    @Override
    public String toString() {
        return "QuestionAssessmentRequest[questionId=%d, score=%d, notAsked=%s, note omitted]"
                .formatted(questionId, score, notAsked);
    }
}
