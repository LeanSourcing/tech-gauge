package com.lean.techgauge.interview;

import com.lean.techgauge.questionbank.QuestionDifficulty;
import com.lean.techgauge.questionbank.QuestionType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

/**
 * A read-only view of a copied question without its content, for HR's views. It maps the summary columns of
 * {@code interview_question} only, so reading it never loads question texts, expected answers or rubrics.
 * {@link InterviewQuestion} writes the rows.
 */
@Entity
@Immutable
@Table(name = "interview_question")
class InterviewQuestionSummary {

    @Id
    private Long id;

    @Column(name = "interview_id")
    private Long interviewId;

    private Long questionId;

    private Long questionVersionId;

    private int questionVersionNumber;

    private Long competencyId;

    private String title;

    @Enumerated(EnumType.STRING)
    @Column(name = "question_type")
    private QuestionType type;

    @Enumerated(EnumType.STRING)
    private QuestionDifficulty difficulty;

    private int estimatedDurationMinutes;

    private Integer allocatedDurationMinutes;

    private int displayOrder;

    protected InterviewQuestionSummary() {
    }

    InterviewQuestionResponse toResponse() {
        return new InterviewQuestionResponse(questionId, questionVersionId, questionVersionNumber, competencyId,
                title, type, difficulty, estimatedDurationMinutes, allocatedDurationMinutes);
    }
}
