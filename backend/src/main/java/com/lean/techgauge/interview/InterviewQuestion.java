package com.lean.techgauge.interview;

import com.lean.techgauge.questionbank.QuestionDifficulty;
import com.lean.techgauge.questionbank.QuestionType;
import com.lean.techgauge.questionbank.QuestionVersionContent;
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
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.Immutable;

/**
 * The interview's copy of a template question: the content of the question version the template named, with the
 * question's metadata at creation. Never changed. Contains expected answers and rubrics, which HR must not see.
 */
@Entity
@Immutable
@Table(name = "interview_question")
class InterviewQuestion {

    /** Loads the follow-up questions of a whole interview in one query; an interview has at most 50 questions. */
    private static final int BATCH_SIZE = 50;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long questionId;

    @Column(nullable = false)
    private Long questionVersionId;

    @Column(nullable = false)
    private int questionVersionNumber;

    @Column(nullable = false)
    private Long competencyId;

    @Column(nullable = false)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(name = "question_type", nullable = false)
    private QuestionType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private QuestionDifficulty difficulty;

    @Column(nullable = false)
    private int estimatedDurationMinutes;

    private Integer allocatedDurationMinutes;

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

    @Column(nullable = false)
    private int displayOrder;

    @ElementCollection
    @CollectionTable(name = "interview_question_follow_up", joinColumns = @JoinColumn(name = "interview_question_id"))
    @OrderColumn(name = "position")
    @Column(name = "text", nullable = false)
    @BatchSize(size = BATCH_SIZE)
    private List<String> followUpQuestions = new ArrayList<>();

    protected InterviewQuestion() {
    }

    InterviewQuestion(QuestionVersionContent content, Integer allocatedDurationMinutes, int displayOrder) {
        this.questionId = content.questionId();
        this.questionVersionId = content.versionId();
        this.questionVersionNumber = content.versionNumber();
        this.competencyId = content.competencyId();
        this.title = content.title();
        this.type = content.type();
        this.difficulty = content.difficulty();
        this.estimatedDurationMinutes = content.estimatedDurationMinutes();
        this.allocatedDurationMinutes = allocatedDurationMinutes;
        this.questionText = content.questionText();
        this.expectedAnswer = content.expectedAnswer();
        this.rubricScore1 = content.rubric().get(0);
        this.rubricScore2 = content.rubric().get(1);
        this.rubricScore3 = content.rubric().get(2);
        this.rubricScore4 = content.rubric().get(3);
        this.rubricScore5 = content.rubric().get(4);
        this.practicalScenario = content.practicalScenario();
        this.displayOrder = displayOrder;
        this.followUpQuestions = new ArrayList<>(content.followUpQuestions());
    }

    Long getQuestionId() {
        return questionId;
    }

    Long getQuestionVersionId() {
        return questionVersionId;
    }

    int getQuestionVersionNumber() {
        return questionVersionNumber;
    }

    Long getCompetencyId() {
        return competencyId;
    }

    String getTitle() {
        return title;
    }

    QuestionType getType() {
        return type;
    }

    QuestionDifficulty getDifficulty() {
        return difficulty;
    }

    int getEstimatedDurationMinutes() {
        return estimatedDurationMinutes;
    }

    Integer getAllocatedDurationMinutes() {
        return allocatedDurationMinutes;
    }

    String getQuestionText() {
        return questionText;
    }

    String getExpectedAnswer() {
        return expectedAnswer;
    }

    /** The five rubric levels, for the scores 1 to 5. */
    List<String> getRubric() {
        return List.of(rubricScore1, rubricScore2, rubricScore3, rubricScore4, rubricScore5);
    }

    String getPracticalScenario() {
        return practicalScenario;
    }

    List<String> getFollowUpQuestions() {
        return List.copyOf(followUpQuestions);
    }
}
