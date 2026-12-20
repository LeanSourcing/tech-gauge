package com.lean.techgauge.template;

import com.lean.techgauge.engineeringrole.EngineeringRoleReference;
import com.lean.techgauge.seniority.SeniorityLevelReference;
import java.time.Instant;
import java.util.List;

/**
 * Template details with its competencies and questions in order, never the questions' content.
 * {@code activationIssues} lists what would prevent activating the template now, for example a competency without
 * questions; it is empty for an archived template. An active template lists issues only when something it refers to
 * changed later, such as its role being deactivated.
 */
record InterviewTemplateResponse(
        Long id,
        String name,
        String description,
        EngineeringRoleReference engineeringRole,
        SeniorityLevelReference seniorityLevel,
        int durationMinutes,
        TemplateStatus status,
        long version,
        Instant createdAt,
        Instant updatedAt,
        int totalWeight,
        int totalAllocatedMinutes,
        List<TemplateCompetencyResponse> competencies,
        List<TemplateQuestionResponse> questions,
        List<String> activationIssues) {
}
