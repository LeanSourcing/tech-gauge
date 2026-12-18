package com.lean.techgauge.engineeringrole;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** The complete, ordered competency set of a role. The list order becomes the display order. */
record ReplaceRoleCompetenciesRequest(
        @NotNull
        @Size(max = 50)
        List<@NotNull @Valid RoleCompetencyRequest> competencies,

        @NotNull
        Long version) {
}
