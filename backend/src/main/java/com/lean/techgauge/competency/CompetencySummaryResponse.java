package com.lean.techgauge.competency;


/** A competency in a list. It never includes the evaluation criteria, because every application role can list. */
record CompetencySummaryResponse(
        Long id, String name, String description, CompetencyCategory category, boolean active, long version) {

    static CompetencySummaryResponse from(Competency competency) {
        return new CompetencySummaryResponse(competency.getId(), competency.getName(), competency.getDescription(),
                competency.getCategory(), competency.isActive(), competency.getVersion());
    }
}
