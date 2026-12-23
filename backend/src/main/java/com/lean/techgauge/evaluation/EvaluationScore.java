package com.lean.techgauge.evaluation;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * The score and evidence of one of the interview's competencies. Stored only when one of them is there; the
 * interview ID is repeated so that the database ensures the competency belongs to the evaluation's interview. The
 * score has two decimals: calculated from the competency's scored questions (D1), or entered as a whole score for a
 * competency without questions (D6).
 */
@Embeddable
class EvaluationScore {

    @Column(nullable = false)
    private Long interviewId;

    @Column(nullable = false)
    private Long competencyId;

    private BigDecimal score;

    private String evidence;

    protected EvaluationScore() {
    }

    EvaluationScore(Long interviewId, Long competencyId, BigDecimal score, String evidence) {
        this.interviewId = interviewId;
        this.competencyId = competencyId;
        // Two decimals, as the column stores them, so that a score compares equal to its stored value. Without a
        // rounding mode on purpose: a score with more decimals is a bug and fails here rather than being rounded
        this.score = score == null ? null : score.setScale(EvaluationScoring.SCALE);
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

    BigDecimal getScore() {
        return score;
    }

    String getEvidence() {
        return evidence;
    }
}
