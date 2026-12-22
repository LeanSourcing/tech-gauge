package com.lean.techgauge.interview;

import com.lean.techgauge.competency.CompetencyCategory;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/**
 * The interview's copy of a template competency: its weight and threshold, with the competency's name and category
 * at creation. Never changed.
 */
@Embeddable
class InterviewCompetency {

    @Column(nullable = false)
    private Long competencyId;

    @Column(nullable = false)
    private String competencyName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CompetencyCategory competencyCategory;

    @Column(nullable = false)
    private int weight;

    @Column(nullable = false)
    private boolean mandatory;

    private Integer minimumScore;

    @Column(nullable = false)
    private int displayOrder;

    protected InterviewCompetency() {
    }

    InterviewCompetency(Long competencyId, String competencyName, CompetencyCategory competencyCategory, int weight,
            boolean mandatory, Integer minimumScore, int displayOrder) {
        this.competencyId = competencyId;
        this.competencyName = competencyName;
        this.competencyCategory = competencyCategory;
        this.weight = weight;
        this.mandatory = mandatory;
        this.minimumScore = minimumScore;
        this.displayOrder = displayOrder;
    }

    Long getCompetencyId() {
        return competencyId;
    }

    String getCompetencyName() {
        return competencyName;
    }

    CompetencyCategory getCompetencyCategory() {
        return competencyCategory;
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
