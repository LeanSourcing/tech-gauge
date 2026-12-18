package com.lean.techgauge.competency;

import com.lean.techgauge.common.TextRules;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Replaces the editable fields; an omitted description is cleared. */
record UpdateCompetencyRequest(
        @NotNull
        @Size(max = 100)
        @Pattern(regexp = TextRules.SINGLE_LINE, message = TextRules.SINGLE_LINE_MESSAGE)
        String name,

        @Size(max = 2000)
        @Pattern(regexp = TextRules.MULTI_LINE, message = TextRules.MULTI_LINE_MESSAGE)
        String description,

        @NotNull
        CompetencyCategory category,

        @NotNull
        @Size(max = 4000)
        @Pattern(regexp = TextRules.REQUIRED_MULTI_LINE, message = TextRules.REQUIRED_MULTI_LINE_MESSAGE)
        String evaluationCriteria,

        @NotNull
        Long version) {
}
