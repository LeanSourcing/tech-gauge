package com.lean.techgauge.engineeringrole;

import com.lean.techgauge.common.TextRules;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Replaces the role's own fields; an omitted description is cleared. The status and the competency set have their
 * own endpoints and are ignored here.
 */
record UpdateEngineeringRoleRequest(
        @NotNull
        @Size(max = 100)
        @Pattern(regexp = TextRules.SINGLE_LINE, message = TextRules.SINGLE_LINE_MESSAGE)
        String name,

        @Size(max = 2000)
        @Pattern(regexp = TextRules.MULTI_LINE, message = TextRules.MULTI_LINE_MESSAGE)
        String description,

        @NotNull
        UUID seniorityLevelId,

        @NotNull
        @Min(15)
        @Max(480)
        Integer defaultDurationMinutes,

        @NotNull
        Long version) {
}
