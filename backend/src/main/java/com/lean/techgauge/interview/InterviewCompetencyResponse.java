package com.lean.techgauge.interview;

import com.lean.techgauge.competency.CompetencyCategory;

/** A competency as copied into the interview: the name and category at creation. */
record InterviewCompetencyResponse(
        Long competencyId,
        String name,
        CompetencyCategory category,
        int weight,
        boolean mandatory,
        Integer minimumScore) {
}
