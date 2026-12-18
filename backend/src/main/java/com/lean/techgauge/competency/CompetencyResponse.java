package com.lean.techgauge.competency;

import java.util.UUID;

/** Competency details, including the evaluation criteria. Returned only to technical administrators. */
record CompetencyResponse(
        UUID id,
        String name,
        String description,
        CompetencyCategory category,
        String evaluationCriteria,
        boolean active,
        long version) {

    static CompetencyResponse from(Competency competency) {
        return new CompetencyResponse(competency.getId(), competency.getName(), competency.getDescription(),
                competency.getCategory(), competency.getEvaluationCriteria(), competency.isActive(),
                competency.getVersion());
    }
}
