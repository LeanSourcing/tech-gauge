package com.lean.techgauge.evaluation;

import com.lean.techgauge.common.TextRules;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Replaces the whole content of a draft: omitted fields, competencies and questions are cleared. A draft may be
 * incomplete; the submission checks it. Blank texts are stored as none. {@link #toString()} leaves the texts out, so
 * that they never reach a log.
 */
record UpdateEvaluationRequest(
        Recommendation recommendation,

        @Size(max = EvaluationRules.GENERAL_FEEDBACK_MAX_LENGTH)
        @Pattern(regexp = TextRules.MULTI_LINE, message = TextRules.MULTI_LINE_MESSAGE)
        String generalFeedback,

        @Size(max = EvaluationRules.STRENGTHS_MAX_LENGTH)
        @Pattern(regexp = TextRules.MULTI_LINE, message = TextRules.MULTI_LINE_MESSAGE)
        String strengths,

        @Size(max = EvaluationRules.WEAKNESSES_MAX_LENGTH)
        @Pattern(regexp = TextRules.MULTI_LINE, message = TextRules.MULTI_LINE_MESSAGE)
        String weaknesses,

        @Size(max = EvaluationRules.MAX_SCORES)
        List<@NotNull @Valid EvaluationScoreRequest> scores,
        @Size(max = EvaluationRules.MAX_QUESTIONS)
        List<@NotNull @Valid QuestionAssessmentRequest> questions,

        @NotNull
        Long version) {

    @Override
    public String toString() {
        return "UpdateEvaluationRequest[recommendation=%s, version=%d, texts omitted]"
                .formatted(recommendation, version);
    }
}
