package com.lean.techgauge.engineeringrole;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.UUID;

/**
 * A competency required by an engineering role. It refers to the competency by ID only, so that the modules stay
 * independent; the database enforces the reference.
 */
@Embeddable
class RoleCompetency {

    @Column(nullable = false)
    private UUID competencyId;

    @Column(nullable = false)
    private int weight;

    @Column(nullable = false)
    private boolean mandatory;

    private Integer minimumScore;

    private Integer expectedScore;

    @Column(nullable = false)
    private int displayOrder;

    protected RoleCompetency() {
    }

    RoleCompetency(UUID competencyId, int weight, boolean mandatory, Integer minimumScore, Integer expectedScore,
            int displayOrder) {
        this.competencyId = competencyId;
        this.weight = weight;
        this.mandatory = mandatory;
        this.minimumScore = minimumScore;
        this.expectedScore = expectedScore;
        this.displayOrder = displayOrder;
    }

    UUID getCompetencyId() {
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

    Integer getExpectedScore() {
        return expectedScore;
    }

    int getDisplayOrder() {
        return displayOrder;
    }
}
