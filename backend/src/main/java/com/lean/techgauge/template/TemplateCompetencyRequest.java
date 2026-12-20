package com.lean.techgauge.template;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** One competency of a template. Scores use the 1–5 scale; rules that combine fields are checked by the service. */
record TemplateCompetencyRequest(
        @NotNull
        Long competencyId,

        @NotNull
        @Min(1)
        @Max(100)
        Integer weight,

        @NotNull
        Boolean mandatory,

        @Min(1)
        @Max(5)
        Integer minimumScore) {
}
