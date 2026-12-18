package com.lean.techgauge.seniority;

import com.lean.techgauge.common.TextRules;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Replaces the editable fields; an omitted description is cleared. The code cannot change after creation,
 * so a code in the request body is ignored.
 */
record UpdateSeniorityLevelRequest(
        @NotNull
        @Size(max = 100)
        @Pattern(regexp = TextRules.SINGLE_LINE, message = TextRules.SINGLE_LINE_MESSAGE)
        String name,

        @Size(max = 2000)
        @Pattern(regexp = TextRules.MULTI_LINE, message = TextRules.MULTI_LINE_MESSAGE)
        String description,

        @NotNull
        @Min(0)
        Integer displayOrder,

        @NotNull
        Long version) {
}
