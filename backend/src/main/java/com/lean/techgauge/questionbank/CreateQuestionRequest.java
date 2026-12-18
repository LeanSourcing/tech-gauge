package com.lean.techgauge.questionbank;

import static com.lean.techgauge.questionbank.QuestionRules.TAG;
import static com.lean.techgauge.questionbank.QuestionRules.TAG_MESSAGE;

import com.lean.techgauge.common.TextRules;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/** Creates a DRAFT question with its first content version. Omitted tags mean none. */
record CreateQuestionRequest(
        @NotNull
        @Size(max = 200)
        @Pattern(regexp = TextRules.SINGLE_LINE, message = TextRules.SINGLE_LINE_MESSAGE)
        String title,

        @NotNull
        UUID competencyId,

        @NotNull
        QuestionType type,

        @NotNull
        QuestionDifficulty difficulty,

        @NotNull
        @Min(1)
        @Max(120)
        Integer estimatedDurationMinutes,

        @NotNull
        @Size(min = 1, max = 20)
        List<@NotNull UUID> seniorityLevelIds,

        @Size(max = 10)
        List<@NotNull @Size(max = 50) @Pattern(regexp = TAG, message = TAG_MESSAGE) String> tags,

        @NotNull
        @Valid
        QuestionContentRequest content) {
}
