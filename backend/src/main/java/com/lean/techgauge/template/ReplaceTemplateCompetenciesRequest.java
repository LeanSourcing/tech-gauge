package com.lean.techgauge.template;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** The complete, ordered competency set of a template. The list order becomes the display order. */
record ReplaceTemplateCompetenciesRequest(
        @NotNull
        @Size(max = 50)
        List<@NotNull @Valid TemplateCompetencyRequest> competencies,

        @NotNull
        Long version) {
}
