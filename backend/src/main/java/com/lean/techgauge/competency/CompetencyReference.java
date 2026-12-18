package com.lean.techgauge.competency;

import java.util.UUID;

/** The public view of a competency for other modules. It never contains the evaluation criteria. */
public record CompetencyReference(UUID id, String name, CompetencyCategory category, boolean active) {

    static CompetencyReference from(Competency competency) {
        return new CompetencyReference(
                competency.getId(), competency.getName(), competency.getCategory(), competency.isActive());
    }
}
