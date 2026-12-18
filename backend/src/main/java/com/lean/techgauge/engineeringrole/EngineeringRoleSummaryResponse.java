package com.lean.techgauge.engineeringrole;

import com.lean.techgauge.seniority.SeniorityLevelReference;
import java.util.UUID;

/** A role in a list, without its competencies. */
record EngineeringRoleSummaryResponse(
        UUID id,
        String name,
        String description,
        SeniorityLevelReference seniorityLevel,
        int defaultDurationMinutes,
        boolean active,
        long version) {
}
