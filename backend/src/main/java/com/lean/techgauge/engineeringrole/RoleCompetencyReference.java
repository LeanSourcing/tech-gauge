package com.lean.techgauge.engineeringrole;

/** A competency of a role, for other modules: for example, to start an interview template from the role. */
public record RoleCompetencyReference(Long competencyId, int weight, boolean mandatory, Integer minimumScore) {

    static RoleCompetencyReference from(RoleCompetency competency) {
        return new RoleCompetencyReference(competency.getCompetencyId(), competency.getWeight(),
                competency.isMandatory(), competency.getMinimumScore());
    }
}
