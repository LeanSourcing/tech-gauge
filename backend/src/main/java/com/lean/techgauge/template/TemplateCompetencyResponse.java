package com.lean.techgauge.template;

import com.lean.techgauge.competency.CompetencyReference;

/**
 * A competency of a template. {@code competency.active} is false when it was deactivated after selection;
 * {@code questionCount} counts the template's questions that belong to it.
 */
record TemplateCompetencyResponse(
        CompetencyReference competency,
        int weight,
        boolean mandatory,
        Integer minimumScore,
        int questionCount) {
}
