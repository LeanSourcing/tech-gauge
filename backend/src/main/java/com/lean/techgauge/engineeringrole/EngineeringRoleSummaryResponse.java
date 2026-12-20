package com.lean.techgauge.engineeringrole;

import com.lean.techgauge.seniority.SeniorityLevelReference;

/** A role in a list, without its competencies. */
record EngineeringRoleSummaryResponse(
        Long id,
        String name,
        String description,
        SeniorityLevelReference seniorityLevel,
        int defaultDurationMinutes,
        boolean active,
        long version) {
}
