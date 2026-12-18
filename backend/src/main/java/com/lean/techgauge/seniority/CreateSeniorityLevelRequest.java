package com.lean.techgauge.seniority;

import com.lean.techgauge.common.TextRules;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

record CreateSeniorityLevelRequest(
        @NotNull
        @Size(max = 50)
        @Pattern(regexp = "[A-Z][A-Z0-9_]*",
                message = "must start with an uppercase letter and contain only uppercase letters, digits and underscores")
        String code,

        @NotNull
        @Size(max = 100)
        @Pattern(regexp = TextRules.SINGLE_LINE, message = TextRules.SINGLE_LINE_MESSAGE)
        String name,

        @Size(max = 2000)
        @Pattern(regexp = TextRules.MULTI_LINE, message = TextRules.MULTI_LINE_MESSAGE)
        String description,

        @NotNull
        @Min(0)
        Integer displayOrder) {
}
