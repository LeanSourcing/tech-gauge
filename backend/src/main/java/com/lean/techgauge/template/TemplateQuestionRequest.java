package com.lean.techgauge.template;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * One question of a template. {@code questionVersionId} may name the version already in the template or the
 * question's current version; without it, a question already in the template keeps its version and a new one gets the
 * current version.
 */
record TemplateQuestionRequest(
        @NotNull
        Long questionId,

        Long questionVersionId,

        @Min(1)
        @Max(120)
        Integer allocatedDurationMinutes) {
}
