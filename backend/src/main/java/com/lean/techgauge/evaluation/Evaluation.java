package com.lean.techgauge.evaluation;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * One interviewer's assessment of an interview. The interview and the interviewer are referred to by ID only, so
 * that the modules stay independent; the database ensures the interviewer is assigned to the interview. There is no
 * {@code toString} with the fields on purpose: the texts are confidential.
 */
@Entity
@Table(name = "evaluation")
class Evaluation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Long interviewId;

    @Column(nullable = false, updatable = false)
    private Long interviewerUserId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EvaluationStatus status = EvaluationStatus.DRAFT;

    @Enumerated(EnumType.STRING)
    private Recommendation recommendation;

    private String generalFeedback;

    private String strengths;

    private String weaknesses;

    private Instant submittedAt;

    @Version
    private Long version;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    /** Part of the evaluation's state: changing it increments the evaluation's version. */
    @ElementCollection
    @CollectionTable(name = "evaluation_score", joinColumns = @JoinColumn(name = "evaluation_id"))
    private List<EvaluationScore> scores = new ArrayList<>();

    /**
     * The marks of the questions (Q1), part of the evaluation's state like the scores. Loaded for all the evaluations
     * of a query at once (one more query), since the scores are already fetched with them and two lists cannot be.
     */
    @ElementCollection
    @CollectionTable(name = "evaluation_question", joinColumns = @JoinColumn(name = "evaluation_id"))
    @Fetch(FetchMode.SUBSELECT)
    private List<QuestionAssessment> questions = new ArrayList<>();

    protected Evaluation() {
    }

    Evaluation(Long interviewId, Long interviewerUserId) {
        this.interviewId = interviewId;
        this.interviewerUserId = interviewerUserId;
    }

    /**
     * Replaces the whole content of a draft. Returns false, changing nothing, when the content is the same, so that
     * the version stays; each competency and each question has at most one entry, so their order does not matter.
     */
    boolean update(Recommendation recommendation, String generalFeedback, String strengths, String weaknesses,
            Collection<EvaluationScore> scores, Collection<QuestionAssessment> questions) {
        if (this.recommendation == recommendation && Objects.equals(this.generalFeedback, generalFeedback)
                && Objects.equals(this.strengths, strengths) && Objects.equals(this.weaknesses, weaknesses)
                && new HashSet<>(this.scores).equals(new HashSet<>(scores))
                && new HashSet<>(this.questions).equals(new HashSet<>(questions))) {
            return false;
        }
        this.questions.clear();
        this.questions.addAll(questions);
        this.recommendation = recommendation;
        this.generalFeedback = generalFeedback;
        this.strengths = strengths;
        this.weaknesses = weaknesses;
        this.scores.clear();
        this.scores.addAll(scores);
        return true;
    }

    void submit(Instant submittedAt) {
        this.status = EvaluationStatus.SUBMITTED;
        this.submittedAt = submittedAt;
    }

    Long getId() {
        return id;
    }

    Long getInterviewId() {
        return interviewId;
    }

    Long getInterviewerUserId() {
        return interviewerUserId;
    }

    EvaluationStatus getStatus() {
        return status;
    }

    Recommendation getRecommendation() {
        return recommendation;
    }

    String getGeneralFeedback() {
        return generalFeedback;
    }

    String getStrengths() {
        return strengths;
    }

    String getWeaknesses() {
        return weaknesses;
    }

    Instant getSubmittedAt() {
        return submittedAt;
    }

    Long getVersion() {
        return version;
    }

    Instant getCreatedAt() {
        return createdAt;
    }

    Instant getUpdatedAt() {
        return updatedAt;
    }

    List<EvaluationScore> getScores() {
        return List.copyOf(scores);
    }

    List<QuestionAssessment> getQuestions() {
        return List.copyOf(questions);
    }
}
