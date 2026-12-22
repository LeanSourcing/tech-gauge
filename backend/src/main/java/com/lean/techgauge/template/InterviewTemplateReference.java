package com.lean.techgauge.template;

/** A template as other modules see it, without its competencies and questions. */
public record InterviewTemplateReference(Long id, String name, Long engineeringRoleId, int durationMinutes,
        long version) {

    static InterviewTemplateReference from(InterviewTemplate template) {
        return new InterviewTemplateReference(template.getId(), template.getName(), template.getEngineeringRoleId(),
                template.getDurationMinutes(), template.getVersion());
    }
}
