package com.lean.techgauge.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lean.techgauge.TestcontainersConfiguration;
import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** The database rules of migration 015, checked without the service, and the number of queries of each operation. */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@Import(TestcontainersConfiguration.class)
class EvaluationPersistenceTests {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EvaluationService service;

    @Autowired
    private EvaluationResultsService resultsService;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private EvaluationTestData data;
    private EvaluationTestData.Setup setup;
    private Long interview;

    @BeforeEach
    void setUp() {
        data = new EvaluationTestData(jdbcTemplate);
        setup = data.standard();
        interview = data.interviewWithQuestions(setup, "IN_PROGRESS", List.of(setup.grace(), setup.barbara()));
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    @Test
    void databaseAcceptsOnlyAssignedInterviewersOncePerInterview() {
        Long other = data.user("Alan", "Turing", "INTERVIEWER");
        insertEvaluation(setup.grace(), "DRAFT", null, null, false);

        assertThatThrownBy(() -> insertEvaluation(setup.grace(), "DRAFT", null, null, false))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_evaluation_interview_interviewer");
        assertThatThrownBy(() -> insertEvaluation(other, "DRAFT", null, null, false))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_evaluation_interview_interviewer");
    }

    @ParameterizedTest
    @CsvSource({
            "DONE,      ,       ,       false, ck_evaluation_status",
            "DRAFT,     MAYBE,  ,       false, ck_evaluation_recommendation",
            "DRAFT,     ,       ' ',    false, ck_evaluation_general_feedback",
            "DRAFT,     YES,    Good.,  true,  ck_evaluation_submission",
            "SUBMITTED, ,       Good.,  true,  ck_evaluation_submission",
            "SUBMITTED, YES,    ,       true,  ck_evaluation_submission",
            "SUBMITTED, YES,    Good.,  false, ck_evaluation_submission"
    })
    void databaseRejectsInvalidEvaluations(String status, String recommendation, String feedback,
            boolean submitted, String expectedError) {
        assertThatThrownBy(() -> insertEvaluation(setup.grace(), status, recommendation, feedback, submitted))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(expectedError);
    }

    @Test
    void databaseAcceptsASubmittedEvaluationWithItsRequiredFields() {
        insertEvaluation(setup.grace(), "SUBMITTED", "STRONG_NO", "Could not explain the basics.", true);

        assertThat(jdbcTemplate.queryForObject("select count(*) from evaluation", Integer.class)).isOne();
    }

    @Test
    void storesScoresWithTwoDecimals() {
        Long evaluation = insertEvaluation(setup.grace(), "DRAFT", null, null, false);

        insertScore(evaluation, interview, setup.java(), new BigDecimal("3.67"), null);

        assertThat(jdbcTemplate.queryForObject("select score from evaluation_score where evaluation_id = ?",
                BigDecimal.class, evaluation)).isEqualTo(new BigDecimal("3.67"));
        assertThat(jdbcTemplate.queryForObject("""
                select numeric_precision || ',' || numeric_scale from information_schema.columns
                where table_name = 'evaluation_score' and column_name = 'score'
                """, String.class)).isEqualTo("3,2");
    }

    @ParameterizedTest
    @CsvSource({
            "0, ,       ck_evaluation_score_score",
            "0.99, ,    ck_evaluation_score_score",
            "5.01, ,    ck_evaluation_score_score",
            "6, ,       ck_evaluation_score_score",
            " , ' ',    ck_evaluation_score_evidence",
            " , ,       ck_evaluation_score_content"
    })
    void databaseRejectsInvalidScores(BigDecimal score, String evidence, String expectedError) {
        Long evaluation = insertEvaluation(setup.grace(), "DRAFT", null, null, false);

        assertThatThrownBy(() -> insertScore(evaluation, interview, setup.java(), score, evidence))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(expectedError);
    }

    @Test
    void databaseScoresOnlyTheCompetenciesOfTheEvaluationsInterview() {
        Long evaluation = insertEvaluation(setup.grace(), "DRAFT", null, null, false);
        Long otherInterview = data.interviewWithQuestions(setup, "IN_PROGRESS", List.of(setup.grace()));
        Long leadership = data.competency("Leadership", "LEADERSHIP");

        assertThatThrownBy(() -> insertScore(evaluation, interview, leadership, 3, null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_evaluation_score_interview_competency");
        assertThatThrownBy(() -> insertScore(evaluation, otherInterview, setup.java(), 3, null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_evaluation_score_evaluation");
        insertScore(evaluation, interview, setup.java(), 3, null);
        assertThatThrownBy(() -> insertScore(evaluation, interview, setup.java(), 4, null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("pk_evaluation_score");
    }

    @ParameterizedTest
    @CsvSource({
            "0, false, ,     ck_evaluation_question_score",
            "6, false, ,     ck_evaluation_question_score",
            " , false, ' ',  ck_evaluation_question_note",
            "3, true,  ,     ck_evaluation_question_not_asked",
            " , false, ,     ck_evaluation_question_content"
    })
    void databaseRejectsInvalidQuestionMarks(Integer score, boolean notAsked, String note, String expectedError) {
        Long evaluation = insertEvaluation(setup.grace(), "DRAFT", null, null, false);

        assertThatThrownBy(() -> insertQuestion(evaluation, interview, setup.javaQuestion(), score, notAsked, note))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(expectedError);
    }

    @Test
    void databaseAcceptsEachKindOfQuestionMark() {
        Long evaluation = insertEvaluation(setup.grace(), "DRAFT", null, null, false);

        insertQuestion(evaluation, interview, setup.javaQuestion(), null, true, null);
        insertQuestion(evaluation, interview, setup.designQuestion(), 4, false, "Note.");

        assertThat(jdbcTemplate.queryForObject("select count(*) from evaluation_question", Integer.class))
                .isEqualTo(2);
    }

    @Test
    void databaseMarksOnlyTheQuestionsOfTheEvaluationsInterview() {
        Long evaluation = insertEvaluation(setup.grace(), "DRAFT", null, null, false);
        Long otherInterview = data.interviewWithQuestions(setup, "IN_PROGRESS", List.of(setup.grace()));
        Long otherQuestion = data.question("Not in the interview", setup.java());

        assertThatThrownBy(() -> insertQuestion(evaluation, interview, otherQuestion, 3, false, null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_evaluation_question_interview_question");
        assertThatThrownBy(() -> insertQuestion(evaluation, otherInterview, setup.javaQuestion(), 3, false, null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_evaluation_question_evaluation");
        insertQuestion(evaluation, interview, setup.javaQuestion(), 3, false, null);
        assertThatThrownBy(() -> insertQuestion(evaluation, interview, setup.javaQuestion(), 4, false, null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("pk_evaluation_question");
    }

    @Test
    void evaluatedInterviewersCannotBeRemovedFromTheInterview() {
        insertEvaluation(setup.grace(), "DRAFT", null, null, false);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "delete from interview_interviewer where interview_id = ? and user_id = ?", interview, setup.grace()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_evaluation_interview_interviewer");
    }

    @Test
    void savesAndSubmitsWithABoundedNumberOfQueries() {
        Long id = service.start(setup.grace(), interview).id();
        Statistics statistics = statistics();

        service.update(setup.grace(), id, new UpdateEvaluationRequest(Recommendation.YES, "Good.", null, null,
                List.of(new EvaluationScoreRequest(setup.java(), null, "Evidence.")),
                List.of(new QuestionAssessmentRequest(setup.javaQuestion(), 4, null, "Note."),
                        new QuestionAssessmentRequest(setup.designQuestion(), 3, null, null)),
                0L));

        // The evaluation and its scores, the locked interview with its competencies and questions, the question
        // marks, the update, the deletes and the inserts of the scores and the marks (one batch each): 11
        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(11);

        statistics.clear();
        assertThat(service.submit(setup.grace(), id, new SubmitEvaluationRequest(1L)).status())
                .isEqualTo(EvaluationStatus.SUBMITTED);
        // The evaluation and its scores, the locked interview with its competencies and question IDs, the update,
        // the audit entry (AUD A6), the question marks for the response
        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(8);

        statistics.clear();
        EvaluationResponse read = service.get(setup.grace(), id);
        assertThat(read.scores()).hasSize(2);
        assertThat(read.questions()).hasSize(2);
        // The evaluation and its scores, the interview with its competencies and question IDs, the question marks
        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(6);
    }

    @Test
    void readsTheResultsWithABoundedNumberOfQueries() {
        Long alan = data.user("Alan", "Turing", "INTERVIEWER");
        Long ada = data.user("Ada", "Byron", "INTERVIEWER");
        Long many = data.interviewWithQuestions(setup, "IN_PROGRESS",
                List.of(setup.grace(), setup.barbara(), alan, ada));
        for (Long interviewer : List.of(setup.grace(), setup.barbara(), alan, ada)) {
            Long id = service.start(interviewer, many).id();
            service.update(interviewer, id, new UpdateEvaluationRequest(Recommendation.YES, "Good.", null, null,
                    List.of(new EvaluationScoreRequest(setup.java(), null, "Evidence.")),
                    List.of(new QuestionAssessmentRequest(setup.javaQuestion(), 4, null, "Note."),
                            new QuestionAssessmentRequest(setup.designQuestion(), 3, null, null)),
                    0L));
            if (!interviewer.equals(ada)) {
                service.submit(interviewer, id, new SubmitEvaluationRequest(1L));
            }
        }
        Statistics statistics = statistics();

        EvaluationResultsResponse results = resultsService.results(many);

        assertThat(results.evaluations()).hasSize(3);
        assertThat(results.evaluations()).allSatisfy(evaluation -> assertThat(evaluation.questions())
                .extracting(QuestionAssessmentResponse::score).containsExactly(3, 4));
        assertThat(results.interviewers()).hasSize(4);
        // The interview, its interviewers, competencies and question IDs, the evaluations with their scores, the
        // question marks of all evaluations at once, the users
        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(7);
    }

    private Statistics statistics() {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        return statistics;
    }

    private Long insertEvaluation(Long interviewer, String status, String recommendation, String feedback,
            boolean submitted) {
        return jdbcTemplate.queryForObject("""
                insert into evaluation (interview_id, interviewer_user_id, status, recommendation, general_feedback,
                    submitted_at, version, created_at, updated_at)
                values (?, ?, ?, ?, ?, case when ? then now() end, 0, now(), now())
                returning id
                """, Long.class, interview, interviewer, status, recommendation, feedback, submitted);
    }

    private void insertQuestion(Long evaluation, Long markedInterview, Long question, Integer score,
            boolean notAsked, String note) {
        jdbcTemplate.update("""
                insert into evaluation_question (evaluation_id, interview_id, question_id, score, not_asked, note)
                values (?, ?, ?, ?, ?, ?)
                """, evaluation, markedInterview, question, score, notAsked, note);
    }

    private void insertScore(Long evaluation, Long scoredInterview, Long competency, Number score,
            String evidence) {
        jdbcTemplate.update("""
                insert into evaluation_score (evaluation_id, interview_id, competency_id, score, evidence)
                values (?, ?, ?, ?, ?)
                """, evaluation, scoredInterview, competency, score, evidence);
    }
}
