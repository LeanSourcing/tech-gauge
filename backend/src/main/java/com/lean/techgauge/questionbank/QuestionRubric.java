package com.lean.techgauge.questionbank;

import com.lean.techgauge.common.TextRules;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/** What an answer looks like at each score of the 1–5 evaluation scale. Used in requests and responses. */
record QuestionRubric(
        @NotNull
        @Size(max = 1000)
        @Pattern(regexp = TextRules.REQUIRED_MULTI_LINE, message = TextRules.REQUIRED_MULTI_LINE_MESSAGE)
        String score1,

        @NotNull
        @Size(max = 1000)
        @Pattern(regexp = TextRules.REQUIRED_MULTI_LINE, message = TextRules.REQUIRED_MULTI_LINE_MESSAGE)
        String score2,

        @NotNull
        @Size(max = 1000)
        @Pattern(regexp = TextRules.REQUIRED_MULTI_LINE, message = TextRules.REQUIRED_MULTI_LINE_MESSAGE)
        String score3,

        @NotNull
        @Size(max = 1000)
        @Pattern(regexp = TextRules.REQUIRED_MULTI_LINE, message = TextRules.REQUIRED_MULTI_LINE_MESSAGE)
        String score4,

        @NotNull
        @Size(max = 1000)
        @Pattern(regexp = TextRules.REQUIRED_MULTI_LINE, message = TextRules.REQUIRED_MULTI_LINE_MESSAGE)
        String score5) {

    static QuestionRubric of(List<String> levels) {
        return new QuestionRubric(levels.get(0), levels.get(1), levels.get(2), levels.get(3), levels.get(4));
    }

    List<String> levels() {
        return List.of(score1, score2, score3, score4, score5);
    }
}
