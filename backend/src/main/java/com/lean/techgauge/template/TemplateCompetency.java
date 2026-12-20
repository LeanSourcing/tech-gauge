package com.lean.techgauge.template;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** A weighted competency of a template. It refers to the competency by ID only; the database enforces the reference. */
@Embeddable
class TemplateCompetency {

    @Column(nullable = false)
    private Long competencyId;

    @Column(nullable = false)
    private int weight;

    @Column(nullable = false)
    private boolean mandatory;

    private Integer minimumScore;

    @Column(nullable = false)
    private int displayOrder;

    protected TemplateCompetency() {
    }

    TemplateCompetency(Long competencyId, int weight, boolean mandatory, Integer minimumScore, int displayOrder) {
        this.competencyId = competencyId;
        this.weight = weight;
        this.mandatory = mandatory;
        this.minimumScore = minimumScore;
        this.displayOrder = displayOrder;
    }

    Long getCompetencyId() {
        return competencyId;
    }

    int getWeight() {
        return weight;
    }

    boolean isMandatory() {
        return mandatory;
    }

    Integer getMinimumScore() {
        return minimumScore;
    }
}
