package com.lean.techgauge.evaluation;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.Objects;

/**
 * The interviewer's optional mark of one question of the interview: a score against its rubric, a note, or that it
 * was not asked (Q1). Stored only when something is entered. The scores of a competency's questions give the
 * competency's score (D1, replacing Q5); a question not asked counts towards none. The interview ID is repeated
 * so that the database ensures the question belongs to the evaluation's interview.
 */
@Embeddable
class QuestionAssessment {

    @Column(nullable = false)
    private Long interviewId;

    @Column(nullable = false)
    private Long questionId;

    private Integer score;

    @Column(nullable = false)
    private boolean notAsked;

    private String note;

    protected QuestionAssessment() {
    }

    QuestionAssessment(Long interviewId, Long questionId, Integer score, boolean notAsked, String note) {
        this.interviewId = interviewId;
        this.questionId = questionId;
        this.score = score;
        this.notAsked = notAsked;
        this.note = note;
    }

    boolean hasContent() {
        return score != null || notAsked || note != null;
    }

    /** Equal when they hold the same content for the same question of the same interview. */
    @Override
    public boolean equals(Object other) {
        return other instanceof QuestionAssessment that && Objects.equals(interviewId, that.interviewId)
                && Objects.equals(questionId, that.questionId) && Objects.equals(score, that.score)
                && notAsked == that.notAsked && Objects.equals(note, that.note);
    }

    @Override
    public int hashCode() {
        return Objects.hash(interviewId, questionId, score, notAsked, note);
    }

    Long getQuestionId() {
        return questionId;
    }

    Integer getScore() {
        return score;
    }

    boolean isNotAsked() {
        return notAsked;
    }

    String getNote() {
        return note;
    }
}
