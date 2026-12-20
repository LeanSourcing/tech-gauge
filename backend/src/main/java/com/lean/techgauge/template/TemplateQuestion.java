package com.lean.techgauge.template;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * A question of a template, with the exact question version selected. The version changes only when an administrator
 * updates it. References are by ID only; the database ensures that the version belongs to the question.
 */
@Embeddable
class TemplateQuestion {

    @Column(nullable = false)
    private Long questionId;

    @Column(nullable = false)
    private Long questionVersionId;

    private Integer allocatedDurationMinutes;

    @Column(nullable = false)
    private int displayOrder;

    protected TemplateQuestion() {
    }

    TemplateQuestion(Long questionId, Long questionVersionId, Integer allocatedDurationMinutes, int displayOrder) {
        this.questionId = questionId;
        this.questionVersionId = questionVersionId;
        this.allocatedDurationMinutes = allocatedDurationMinutes;
        this.displayOrder = displayOrder;
    }

    Long getQuestionId() {
        return questionId;
    }

    Long getQuestionVersionId() {
        return questionVersionId;
    }

    Integer getAllocatedDurationMinutes() {
        return allocatedDurationMinutes;
    }
}
