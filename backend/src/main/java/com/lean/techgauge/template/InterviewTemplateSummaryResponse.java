package com.lean.techgauge.template;

import com.lean.techgauge.engineeringrole.EngineeringRoleReference;
import com.lean.techgauge.seniority.SeniorityLevelReference;
import java.time.Instant;

/** A template in a list, without its competencies and questions. The seniority level is the role's. */
record InterviewTemplateSummaryResponse(
        Long id,
        String name,
        EngineeringRoleReference engineeringRole,
        SeniorityLevelReference seniorityLevel,
        int durationMinutes,
        TemplateStatus status,
        int competencyCount,
        int questionCount,
        long version,
        Instant createdAt,
        Instant updatedAt) {
}
