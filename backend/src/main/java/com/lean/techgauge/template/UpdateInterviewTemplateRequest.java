package com.lean.techgauge.template;

import com.lean.techgauge.common.TextRules;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Replaces the template's own fields; an omitted description is cleared. Changing the role does not change the
 * competency set. The status, competencies and questions have their own endpoints.
 */
record UpdateInterviewTemplateRequest(
        @NotNull
        @Size(max = 100)
        @Pattern(regexp = TextRules.SINGLE_LINE, message = TextRules.SINGLE_LINE_MESSAGE)
        String name,

        @Size(max = 2000)
        @Pattern(regexp = TextRules.MULTI_LINE, message = TextRules.MULTI_LINE_MESSAGE)
        String description,

        @NotNull
        Long engineeringRoleId,

        @NotNull
        @Min(15)
        @Max(480)
        Integer durationMinutes,

        @NotNull
        Long version) {
}
