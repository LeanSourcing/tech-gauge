package com.lean.techgauge.questionbank;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Immutable;

/** One version of a question's content. Versions are never changed or deleted. */
@Entity
@Immutable
@Table(name = "question_version")
class QuestionVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID questionId;

    @Column(nullable = false)
    private int versionNumber;

    @Column(nullable = false)
    private String questionText;

    @Column(nullable = false)
    private String expectedAnswer;

    @Column(name = "rubric_score_1", nullable = false)
    private String rubricScore1;

    @Column(name = "rubric_score_2", nullable = false)
    private String rubricScore2;

    @Column(name = "rubric_score_3", nullable = false)
    private String rubricScore3;

    @Column(name = "rubric_score_4", nullable = false)
    private String rubricScore4;

    @Column(name = "rubric_score_5", nullable = false)
    private String rubricScore5;

    private String practicalScenario;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @ElementCollection
    @CollectionTable(name = "question_version_follow_up", joinColumns = @JoinColumn(name = "question_version_id"))
    @OrderColumn(name = "position")
    @Column(name = "text", nullable = false)
    private List<String> followUpQuestions = new ArrayList<>();

    protected QuestionVersion() {
    }

    QuestionVersion(UUID questionId, int versionNumber, QuestionContent content) {
        this.questionId = questionId;
        this.versionNumber = versionNumber;
        this.questionText = content.questionText();
        this.expectedAnswer = content.expectedAnswer();
        this.rubricScore1 = content.rubric().get(0);
        this.rubricScore2 = content.rubric().get(1);
        this.rubricScore3 = content.rubric().get(2);
        this.rubricScore4 = content.rubric().get(3);
        this.rubricScore5 = content.rubric().get(4);
        this.practicalScenario = content.practicalScenario();
        this.followUpQuestions = new ArrayList<>(content.followUpQuestions());
    }

    UUID getId() {
        return id;
    }

    UUID getQuestionId() {
        return questionId;
    }

    int getVersionNumber() {
        return versionNumber;
    }

    Instant getCreatedAt() {
        return createdAt;
    }

    QuestionContent getContent() {
        return new QuestionContent(questionText, expectedAnswer,
                List.of(rubricScore1, rubricScore2, rubricScore3, rubricScore4, rubricScore5),
                practicalScenario, List.copyOf(followUpQuestions));
    }
}
