package com.lean.techgauge.engineeringrole;

import com.lean.techgauge.competency.CompetencyReference;

/** A competency of a role. {@code competency.active} is false when the competency was deactivated after selection. */
record RoleCompetencyResponse(
        CompetencyReference competency,
        int weight,
        boolean mandatory,
        Integer minimumScore,
        Integer expectedScore) {
}
