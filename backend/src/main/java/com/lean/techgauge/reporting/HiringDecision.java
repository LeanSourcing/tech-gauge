package com.lean.techgauge.reporting;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.data.domain.Persistable;

/**
 * The final hiring decision of a completed interview (RPT H1-H6): one per interview, recorded by one of its hiring
 * managers and never changed (H4), so the entity has no setters and no version. The interview and the user are
 * referred to by ID only, so that the modules stay independent. No {@code toString} with the reason on purpose.
 */
@Entity
@Table(name = "hiring_decision")
class HiringDecision implements Persistable<Long> {

    @Id
    private Long interviewId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private HiringDecisionChoice decision;

    @Column(nullable = false, updatable = false)
    private String reason;

    @Column(nullable = false, updatable = false)
    private Long decidedBy;

    @Column(nullable = false, updatable = false)
    private Instant decidedAt;

    /** The ID is the interview's, so saving cannot tell a new decision by a missing ID. */
    @Transient
    private boolean isNew = true;

    protected HiringDecision() {
    }

    HiringDecision(Long interviewId, HiringDecisionChoice decision, String reason, Long decidedBy) {
        this.interviewId = interviewId;
        this.decision = decision;
        this.reason = reason;
        this.decidedBy = decidedBy;
        // As the database stores it, so that the response and later reads show the same time
        this.decidedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        isNew = false;
    }

    @Override
    public Long getId() {
        return interviewId;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    Long getInterviewId() {
        return interviewId;
    }

    HiringDecisionChoice getDecision() {
        return decision;
    }

    String getReason() {
        return reason;
    }

    Long getDecidedBy() {
        return decidedBy;
    }

    Instant getDecidedAt() {
        return decidedAt;
    }
}
