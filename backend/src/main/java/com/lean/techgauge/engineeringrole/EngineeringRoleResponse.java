package com.lean.techgauge.engineeringrole;

import com.lean.techgauge.seniority.SeniorityLevelReference;
import java.util.List;
import java.util.UUID;

/**
 * Role details with the competency set in display order. The {@code active} flags of the seniority level and the
 * competencies show references that were deactivated after they were selected.
 */
record EngineeringRoleResponse(
        UUID id,
        String name,
        String description,
        SeniorityLevelReference seniorityLevel,
        int defaultDurationMinutes,
        boolean active,
        long version,
        int totalWeight,
        List<RoleCompetencyResponse> competencies) {
}
