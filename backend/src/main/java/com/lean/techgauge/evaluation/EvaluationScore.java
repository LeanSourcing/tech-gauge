package com.lean.techgauge.evaluation;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.Objects;

/**
 * The score and evidence of one of the interview's competencies. Stored only when one of them is entered; the
 * interview ID is repeated so that the database ensures the competency belongs to the evaluation's interview.
 */
@Embeddable
class EvaluationScore {

    @Column(nullable = false)
    private Long interviewId;

    @Column(nullable = false)
    private Long competencyId;

    private Integer score;

    private String evidence;

    protected EvaluationScore() {
    }

    EvaluationScore(Long interviewId, Long competencyId, Integer score, String evidence) {
        this.interviewId = interviewId;
        this.competencyId = competencyId;
        this.score = score;
        this.evidence = evidence;
    }

    boolean hasContent() {
        return score != null || evidence != null;
    }

    /** Equal when they hold the same content for the same competency of the same interview. */
    @Override
    public boolean equals(Object other) {
        return other instanceof EvaluationScore that && Objects.equals(interviewId, that.interviewId)
                && Objects.equals(competencyId, that.competencyId) && Objects.equals(score, that.score)
                && Objects.equals(evidence, that.evidence);
    }

    @Override
    public int hashCode() {
        return Objects.hash(interviewId, competencyId, score, evidence);
    }

    Long getCompetencyId() {
        return competencyId;
    }

    Integer getScore() {
        return score;
    }

    String getEvidence() {
        return evidence;
    }
}
