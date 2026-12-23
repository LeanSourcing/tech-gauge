package com.lean.techgauge.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lean.techgauge.TestcontainersConfiguration;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * The competency scores calculated from the scores of the competency's questions (Step 41, D1-D6, D8, D10): the mean
 * of the scored questions with two decimals, calculated by the backend on every save; entered by hand only for a
 * competency without questions; every question marked before submitting.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CompetencyScoreCalculationApiTests {

    private static final String INTERVIEWS = "/api/v1/interviews/";
    private static final String EVALUATIONS = "/api/v1/evaluations/";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private EvaluationTestData data;
    private EvaluationTestData.Setup setup;
    private Long grace;
    private Long barbara;
    /** A second Java question: Java has two questions, System Design one. */
    private Long secondJavaQuestion;

    @BeforeEach
    void setUp() {
        data = new EvaluationTestData(jdbcTemplate);
        setup = data.standard();
        grace = setup.grace();
        barbara = setup.barbara();
        secondJavaQuestion = data.question("Virtual threads", setup.java());
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    @Test
    void calculatesACompetencyScoreAsTheMeanOfItsScoredQuestions() throws Exception {
        Long interview = interviewWithTwoJavaQuestions(List.of(grace));
        Long evaluation = start(interview, grace);

        save(evaluation, grace, body(0, marks(4, 3, null), ""))
                .andExpect(status().isOk())
                // Java (4 + 3) / 2; System Design has no scored question yet
                .andExpect(jsonPath("$.scores[*].competencyId").value(contains(setup.java().intValue(),
                        setup.design().intValue())))
                .andExpect(jsonPath("$.scores[0].score").value(3.5))
                .andExpect(jsonPath("$.scores[1].score").value(nullValue()))
                .andExpect(jsonPath("$.version").value(1));
        assertThat(storedScore(evaluation, setup.java())).isEqualTo(new BigDecimal("3.50"));
        // No row for a competency without a score or evidence
        assertThat(jdbcTemplate.queryForObject("select count(*) from evaluation_score where evaluation_id = ?",
                Integer.class, evaluation)).isOne();
    }

    @Test
    void leavesQuestionsThatWereNotAskedOutAndRoundsToTwoDecimals() throws Exception {
        Long interview = interviewWithTwoJavaQuestions(List.of(grace));
        Long evaluation = start(interview, grace);

        save(evaluation, grace, body(0, marks(5, "notAsked", 2), "")).andExpect(status().isOk())
                .andExpect(jsonPath("$.scores[0].score").value(5.0))
                .andExpect(jsonPath("$.scores[1].score").value(2.0));
        assertThat(storedScore(evaluation, setup.java())).isEqualTo(new BigDecimal("5.00"));

        // A third Java question: (4 + 4 + 3) / 3 = 3.666... → 3.67
        Long thirdJavaQuestion = data.question("The memory model", setup.java());
        data.addQuestion(interview, thirdJavaQuestion, 3);
        save(evaluation, grace, body(1, """
                {"questionId": %d, "score": 4}, {"questionId": %d, "score": 4}, {"questionId": %d, "score": 3}
                """.formatted(setup.javaQuestion(), secondJavaQuestion, thirdJavaQuestion), ""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scores[0].score").value(3.67));
        assertThat(storedScore(evaluation, setup.java())).isEqualTo(new BigDecimal("3.67"));
    }

    @Test
    void recalculatesOnEverySaveAndKeepsTheEvidenceWithoutAScore() throws Exception {
        Long interview = interviewWithTwoJavaQuestions(List.of(grace));
        Long evaluation = start(interview, grace);
        save(evaluation, grace, body(0, marks(4, 3, 5), "")).andExpect(status().isOk());

        save(evaluation, grace, body(1, marks(2, null, 5), evidence(setup.java(), "Knew the memory model.")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scores[0].score").value(2.0))
                .andExpect(jsonPath("$.version").value(2));
        // Without a scored question the score goes; the evidence stays
        save(evaluation, grace, body(2, marks("notAsked", null, 5), evidence(setup.java(), "Knew the memory model.")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scores[0].score").value(nullValue()))
                .andExpect(jsonPath("$.scores[0].evidence").value("Knew the memory model."))
                .andExpect(jsonPath("$.scores[1].score").value(5.0));
        assertThat(storedScore(evaluation, setup.java())).isNull();
        // The same marks again: the same calculated scores, so the version stays
        save(evaluation, grace, body(3, marks("notAsked", null, 5), evidence(setup.java(), "Knew the memory model.")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(3));
    }

    @Test
    void refusesAScoreForACompetencyWithQuestions() throws Exception {
        Long interview = interviewWithTwoJavaQuestions(List.of(grace));
        Long evaluation = start(interview, grace);

        save(evaluation, grace, body(0, marks(4, 3, null), """
                "scores": [{"competencyId": %d, "evidence": "Some."}, {"competencyId": %d, "score": 5}],
                """.formatted(setup.java(), setup.design())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("scores[1].score")))
                .andExpect(jsonPath("$.errors[0].message")
                        .value("must be empty: it is calculated from the scores of the competency's questions"));
        assertThat(version(evaluation)).isZero();

        // With other errors in the same request, each keeps its own field
        save(evaluation, grace, body(0, marks(4, 3, null), """
                "scores": [{"competencyId": 999999, "score": 3}, {"competencyId": %d, "score": 5},
                    {"competencyId": %d, "score": 2}],
                """.formatted(setup.design(), setup.design())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(containsInAnyOrder("scores[0].competencyId",
                        "scores[1].score", "scores[2].competencyId")));
    }

    @Test
    void takesTheScoreOfACompetencyWithoutQuestionsAsEntered() throws Exception {
        // Only Java has questions: System Design is scored by hand (D6)
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));
        data.addQuestion(interview, setup.javaQuestion(), 0);
        Long evaluation = start(interview, grace);

        save(evaluation, grace, """
                {"scores": [{"competencyId": %d, "score": 4, "evidence": "Drew the components."}],
                    "questions": [{"questionId": %d, "score": 2}], "version": 0}
                """.formatted(setup.design(), setup.javaQuestion()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scores[0].score").value(2.0))
                .andExpect(jsonPath("$.scores[1].score").value(4.0));
        assertThat(storedScore(evaluation, setup.design())).isEqualTo(new BigDecimal("4.00"));

        save(evaluation, grace, """
                {"scores": [{"competencyId": %d, "score": 3}], "version": 1}
                """.formatted(setup.java()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("scores[0].score")));
    }

    @Test
    void submitsOnlyWithEveryQuestionMarkedAndEveryCompetencyScored() throws Exception {
        Long interview = interviewWithTwoJavaQuestions(List.of(grace));
        Long evaluation = start(interview, grace);
        // The second Java question unmarked
        save(evaluation, grace, complete(0, marks(4, null, 3))).andExpect(status().isOk());
        submit(evaluation, grace, 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Before it can be submitted, the evaluation needs a score or "
                        + "\"Not asked\" for every question (1 missing). Save them first."));

        // Every Java question not asked: Java has no score
        save(evaluation, grace, complete(1, marks("notAsked", "notAsked", 3))).andExpect(status().isOk());
        submit(evaluation, grace, 2)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("a score for every competency, from at least "
                        + "one scored question where it has questions (1 missing)")));

        save(evaluation, grace, complete(2, marks(4, "notAsked", 3))).andExpect(status().isOk());
        submit(evaluation, grace, 3)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.scores[*].score").value(contains(4.0, 3.0)));
    }

    @Test
    void calculatesAgainOnSubmittingADraftWithAScoreEnteredByHandBefore() throws Exception {
        Long interview = interviewWithTwoJavaQuestions(List.of(grace, barbara));
        // As saved before Step 41: a hand score of 5 for Java, whose questions give (4 + 3) / 2
        Long first = start(interview, grace);
        save(first, grace, complete(0, marks(4, 3, 4))).andExpect(status().isOk());
        jdbcTemplate.update("update evaluation_score set score = 5 where evaluation_id = ? and competency_id = ?",
                first, setup.java());

        // Submitted unchanged, as the screen does when nothing was edited
        submit(first, grace, 1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scores[0].score").value(3.5))
                .andExpect(jsonPath("$.version").value(2));
        assertThat(storedScore(first, setup.java())).isEqualTo(new BigDecimal("3.50"));

        // A hand score for Java, whose questions were all not asked: no score, so no submission
        Long second = start(interview, barbara);
        save(second, barbara, complete(0, marks("notAsked", "notAsked", 4))).andExpect(status().isOk());
        jdbcTemplate.update("""
                insert into evaluation_score (evaluation_id, interview_id, competency_id, score, evidence)
                values (?, ?, ?, 4, null)
                """, second, interview, setup.java());
        submit(second, barbara, 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("a score for every competency")));
        assertThat(jdbcTemplate.queryForObject("select status || ':' || version from evaluation where id = ?",
                String.class, second)).isEqualTo("DRAFT:1");
        // The refused submission stored nothing
        assertThat(storedScore(second, setup.java())).isEqualTo(new BigDecimal("4.00"));
    }

    @Test
    void scoresHrsResultsFromTheCalculatedScores() throws Exception {
        Long interview = interviewWithTwoJavaQuestions(List.of(grace, barbara));
        // Grace: Java (4 + 3) / 2 = 3.50, System Design 4; overall 3.50 × 0.6 + 4 × 0.4 = 3.70
        Long first = start(interview, grace);
        save(first, grace, complete(0, marks(4, 3, 4))).andExpect(status().isOk());
        submit(first, grace, 1).andExpect(status().isOk());
        // Barbara: Java (2 + 3) / 2 = 2.50, System Design 2; overall 2.50 × 0.6 + 2 × 0.4 = 2.30
        Long second = start(interview, barbara);
        save(second, barbara, complete(0, marks(2, 3, 2))).andExpect(status().isOk());
        submit(second, barbara, 1).andExpect(status().isOk());

        mockMvc.perform(get(INTERVIEWS + interview + "/evaluations").with(user("hr").roles("HR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.evaluations[*].overallScore").value(contains(3.7, 2.3)))
                .andExpect(jsonPath("$.competencies[0].scores[*].score").value(contains(3.5, 2.5)))
                // Java: (3.50 + 2.50) / 2 = 3.00, the minimum of 3 met, Barbara below it, 1 apart
                .andExpect(jsonPath("$.competencies[0].combinedScore").value(3.0))
                .andExpect(jsonPath("$.competencies[0].thresholdMet").value(true))
                .andExpect(jsonPath("$.competencies[0].interviewersBelowMinimum").value(contains(barbara.intValue())))
                .andExpect(jsonPath("$.competencies[0].interviewersDisagree").value(false))
                // System Design: 4 and 2 are 2 apart
                .andExpect(jsonPath("$.competencies[1].interviewersDisagree").value(true))
                .andExpect(jsonPath("$.overallScore").value(3.0));
    }

    @Test
    void keepsTheStoredScoresOfASubmittedEvaluation() throws Exception {
        Long interview = interviewWithTwoJavaQuestions(List.of(grace));
        Long evaluation = start(interview, grace);
        save(evaluation, grace, complete(0, marks(4, 3, 4))).andExpect(status().isOk());
        submit(evaluation, grace, 1).andExpect(status().isOk());

        // Different marks, entered directly since a submitted evaluation cannot change: the scores are not
        // calculated again on reading (D8)
        jdbcTemplate.update("update evaluation_question set score = 1 where evaluation_id = ?", evaluation);

        mockMvc.perform(get(INTERVIEWS + interview + "/evaluations").with(user("hr").roles("HR")))
                .andExpect(jsonPath("$.evaluations[0].scores[*].score").value(contains(3.5, 4.0)))
                .andExpect(jsonPath("$.evaluations[0].questions[*].score").value(contains(1, 1, 1)));
    }

    /** An interview with the System Design question first, then the two Java questions. */
    private Long interviewWithTwoJavaQuestions(List<Long> interviewers) {
        Long interview = data.interviewWithQuestions(setup, "IN_PROGRESS", interviewers);
        data.addQuestion(interview, secondJavaQuestion, 2);
        return interview;
    }

    /**
     * The marks of the first Java question, the second Java question and the System Design question: a score,
     * "notAsked", or null for no mark.
     */
    private String marks(Object firstJava, Object secondJava, Object design) {
        return String.join(", ", Stream.of(
                        mark(setup.javaQuestion(), firstJava), mark(secondJavaQuestion, secondJava),
                        mark(setup.designQuestion(), design))
                .filter(Objects::nonNull)
                .toList());
    }

    private static String mark(Long question, Object mark) {
        if (mark == null) {
            return null;
        }
        return "notAsked".equals(mark)
                ? "{\"questionId\": %d, \"notAsked\": true}".formatted(question)
                : "{\"questionId\": %d, \"score\": %s}".formatted(question, mark);
    }

    private static String evidence(Long competency, String evidence) {
        return "\"scores\": [{\"competencyId\": %d, \"evidence\": \"%s\"}],".formatted(competency, evidence);
    }

    private static String body(long version, String marks, String scores) {
        return "{" + scores + "\"questions\": [" + marks + "], \"version\": " + version + "}";
    }

    /** A recommendation and general feedback with the given marks: everything a submission needs when complete. */
    private static String complete(long version, String marks) {
        return """
                {"recommendation": "YES", "generalFeedback": "Explained the trade-offs.",
                    "questions": [%s], "version": %d}
                """.formatted(marks, version);
    }

    private BigDecimal storedScore(Long evaluation, Long competency) {
        return jdbcTemplate.query("select score from evaluation_score where evaluation_id = ? and competency_id = ?",
                rs -> rs.next() ? rs.getBigDecimal(1) : null, evaluation, competency);
    }

    private long version(Long evaluation) {
        return jdbcTemplate.queryForObject("select version from evaluation where id = ?", Long.class, evaluation);
    }

    private Long start(Long interview, Long user) throws Exception {
        String body = as(post(INTERVIEWS + interview + "/evaluations"), user)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.parse(body).read("$.id", Long.class);
    }

    private ResultActions save(Long evaluation, Long user, String body) throws Exception {
        return as(json(put(EVALUATIONS + evaluation), body), user);
    }

    private ResultActions submit(Long evaluation, Long user, long version) throws Exception {
        return as(json(post(EVALUATIONS + evaluation + "/submit"), "{\"version\": " + version + "}"), user);
    }

    private ResultActions as(MockHttpServletRequestBuilder request, Long user) throws Exception {
        return mockMvc.perform(request.with(csrf()).with(user(String.valueOf(user)).roles("INTERVIEWER")));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
