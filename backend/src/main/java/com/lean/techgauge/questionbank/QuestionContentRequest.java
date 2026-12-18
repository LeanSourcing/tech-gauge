package com.lean.techgauge.questionbank;

import com.lean.techgauge.common.TextRules;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/** The versioned content of a question. Omitted follow-up questions mean none. */
record QuestionContentRequest(
        @NotNull
        @Size(max = 4000)
        @Pattern(regexp = TextRules.REQUIRED_MULTI_LINE, message = TextRules.REQUIRED_MULTI_LINE_MESSAGE)
        String questionText,

        @NotNull
        @Size(max = 8000)
        @Pattern(regexp = TextRules.REQUIRED_MULTI_LINE, message = TextRules.REQUIRED_MULTI_LINE_MESSAGE)
        String expectedAnswer,

        @NotNull
        @Valid
        QuestionRubric rubric,

        @Size(max = 4000)
        @Pattern(regexp = TextRules.MULTI_LINE, message = TextRules.MULTI_LINE_MESSAGE)
        String practicalScenario,

        @Size(max = 10)
        List<@NotNull @Size(max = 1000)
                @Pattern(regexp = TextRules.REQUIRED_MULTI_LINE, message = TextRules.REQUIRED_MULTI_LINE_MESSAGE)
                String> followUpQuestions) {
}
