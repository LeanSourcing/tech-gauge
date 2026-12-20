package com.lean.techgauge.template;

import com.lean.techgauge.common.TextRules;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A new template starts as a draft, with the active competencies of its role copied with their weights and thresholds.
 * Without a duration, the role's default duration is used.
 */
record CreateInterviewTemplateRequest(
        @NotNull
        @Size(max = 100)
        @Pattern(regexp = TextRules.SINGLE_LINE, message = TextRules.SINGLE_LINE_MESSAGE)
        String name,

        @Size(max = 2000)
        @Pattern(regexp = TextRules.MULTI_LINE, message = TextRules.MULTI_LINE_MESSAGE)
        String description,

        @NotNull
        Long engineeringRoleId,

        @Min(15)
        @Max(480)
        Integer durationMinutes) {
}
