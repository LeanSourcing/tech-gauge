package com.lean.techgauge.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lean.techgauge.TestcontainersConfiguration;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
 * The interviewer's optional marks of the interview's questions (EVA-09, Q1-Q5): saved with the draft, returned to
 * the interviewer and to HR, never part of the scoring.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class EvaluationQuestionApiTests {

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

    @BeforeEach
    void setUp() {
        data = new EvaluationTestData(jdbcTemplate);
        setup = data.standard();
        grace = setup.grace();
        barbara = setup.barbara();
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    @Test
    void startsWithEveryQuestionOfTheInterviewUnmarkedInItsOrder() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));

        as(post(INTERVIEWS + interview + "/evaluations"), grace)
                .andExpect(status().isCreated())
                // The interview's order (design first), not the competencies' order
                .andExpect(jsonPath("$.questions[*].questionId").value(contains(
                        setup.designQuestion().intValue(), setup.javaQuestion().intValue())))
                .andExpect(jsonPath("$.questions[*].notAsked").value(contains(false, false)))
                .andExpect(jsonPath("$.questions[0].score").value(nullValue()))
                .andExpect(jsonPath("$.questions[0].note").value(nullValue()));
    }

    @Test
    void savesTheMarksWithTheDraftAndDropsEmptyOnes() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));
        Long evaluation = start(interview, grace);

        save(evaluation, grace, """
                {"questions": [
                    {"questionId": %d, "score": 4, "note": "  Covered caching.\\n "},
                    {"questionId": %d, "notAsked": true, "note": " \\n "}
                ], "version": 0}
                """.formatted(setup.designQuestion(), setup.javaQuestion()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].score").value(4))
                .andExpect(jsonPath("$.questions[0].notAsked").value(false))
                .andExpect(jsonPath("$.questions[0].note").value("Covered caching."))
                .andExpect(jsonPath("$.questions[1].score").value(nullValue()))
                .andExpect(jsonPath("$.questions[1].notAsked").value(true))
                .andExpect(jsonPath("$.questions[1].note").value(nullValue()))
                .andExpect(jsonPath("$.version").value(1));
        assertThat(jdbcTemplate.queryForObject("select count(*) from evaluation_question", Integer.class))
                .isEqualTo(2);
        as(get(INTERVIEWS + interview + "/evaluations/mine"), grace)
                .andExpect(jsonPath("$.questions[0].note").value("Covered caching."));

        // An empty mark is dropped; an omitted question is cleared
        save(evaluation, grace, """
                {"questions": [{"questionId": %d, "notAsked": false, "note": " "}], "version": 1}
                """.formatted(setup.designQuestion()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[*].notAsked").value(contains(false, false)))
                .andExpect(jsonPath("$.questions[0].score").value(nullValue()))
                .andExpect(jsonPath("$.version").value(2));
        assertThat(jdbcTemplate.queryForObject("select count(*) from evaluation_question", Integer.class)).isZero();
    }

    @Test
    void keepsTheVersionWhenTheSameMarksAreSavedAgain() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));
        Long evaluation = start(interview, grace);
        save(evaluation, grace, marks(0)).andExpect(status().isOk());

        // The same marks in another order, with spaces around the note and "notAsked" spelled out
        save(evaluation, grace, """
                {"questions": [{"questionId": %d, "notAsked": true},
                    {"questionId": %d, "score": 4, "notAsked": false, "note": " Covered caching. "}],
                    "version": 1}
                """.formatted(setup.javaQuestion(), setup.designQuestion()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1));

        // A changed mark alone is a change
        save(evaluation, grace, """
                {"questions": [{"questionId": %d, "notAsked": true},
                    {"questionId": %d, "score": 5, "note": "Covered caching."}], "version": 1}
                """.formatted(setup.javaQuestion(), setup.designQuestion()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "{\"score\": 0}                          | questions[0].score",
            "{\"score\": 6}                          | questions[0].score",
            "{\"score\": 3, \"notAsked\": true}      | questions[0].score",
            "{\"note\": \"\\u0007\"}                 | questions[0].note"
    })
    void rejectsInvalidMarks(String item, String field) throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));
        Long evaluation = start(interview, grace);
        String withQuestion = item.replace("{", "{\"questionId\": %d, ".formatted(setup.javaQuestion()));

        save(evaluation, grace, "{\"questions\": [" + withQuestion + "], \"version\": 0}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value(field));
        assertThat(jdbcTemplate.queryForObject("select version from evaluation where id = ?", Long.class,
                evaluation)).isZero();
    }

    @Test
    void namesTheRuleForAScoreOfAQuestionThatWasNotAsked() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));
        Long evaluation = start(interview, grace);

        save(evaluation, grace, """
                {"questions": [{"questionId": %d, "score": 3, "notAsked": true}], "version": 0}
                """.formatted(setup.javaQuestion()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("must be empty for a question that was not asked"));
    }

    @Test
    void rejectsQuestionsThatAreNotTheInterviewsOrListedTwice() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));
        Long evaluation = start(interview, grace);
        Long other = data.question("Not in the interview", setup.java());

        save(evaluation, grace, """
                {"questions": [{"questionId": %d, "score": 3}, {"questionId": %d, "score": 4},
                    {"questionId": %d, "score": 2}], "version": 0}
                """.formatted(setup.javaQuestion(), other, setup.javaQuestion()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains(
                        "questions[1].questionId", "questions[2].questionId")))
                .andExpect(jsonPath("$.errors[*].message").value(contains(
                        "does not refer to a question of the interview", "is listed more than once")));
        save(evaluation, grace, "{\"questions\": [{\"score\": 3}], \"version\": 0}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("questions[0].questionId"));
        save(evaluation, grace, "{\"questions\": [null], \"version\": 0}").andExpect(status().isBadRequest());
    }

    @Test
    void rejectsTooManyMarksAndTooLongNotes() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));
        Long evaluation = start(interview, grace);
        String many = IntStream.range(0, EvaluationRules.MAX_QUESTIONS + 1)
                .mapToObj(index -> "{\"questionId\": %d}".formatted(1000 + index))
                .collect(Collectors.joining(","));

        save(evaluation, grace, "{\"questions\": [" + many + "], \"version\": 0}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("questions"));
        save(evaluation, grace, """
                {"questions": [{"questionId": %d, "note": "%s"}], "version": 0}
                """.formatted(setup.javaQuestion(), "x".repeat(EvaluationRules.NOTE_MAX_LENGTH + 1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("questions[0].note"));
        save(evaluation, grace, """
                {"questions": [{"questionId": %d, "note": "%s"}], "version": 0}
                """.formatted(setup.javaQuestion(), "x".repeat(EvaluationRules.NOTE_MAX_LENGTH)))
                .andExpect(status().isOk());
    }

    @Test
    void submitsWithoutAnyMarkAndKeepsTheMarksOfASubmittedEvaluation() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace, barbara));
        Long withoutMarks = start(interview, barbara);
        save(withoutMarks, barbara, complete(0, "")).andExpect(status().isOk());
        submit(withoutMarks, barbara, 1).andExpect(status().isOk());

        Long evaluation = start(interview, grace);
        save(evaluation, grace, complete(0, marksJson())).andExpect(status().isOk());
        submit(evaluation, grace, 1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].note").value("Covered caching."));

        save(evaluation, grace, marks(2)).andExpect(status().isConflict());
        as(get(EVALUATIONS + evaluation), grace)
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.questions[0].score").value(4))
                .andExpect(jsonPath("$.questions[1].notAsked").value(true));
    }

    @Test
    void showsHrTheMarksOfSubmittedEvaluationsOnly() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace, barbara));
        Long submitted = start(interview, grace);
        save(submitted, grace, complete(0, marksJson())).andExpect(status().isOk());
        submit(submitted, grace, 1).andExpect(status().isOk());
        Long draft = start(interview, barbara);
        save(draft, barbara, """
                {"questions": [{"questionId": %d, "score": 1, "note": "Draft note of Barbara."}], "version": 0}
                """.formatted(setup.javaQuestion())).andExpect(status().isOk());

        results(interview)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.evaluations[0].questions[*].questionId").value(contains(
                        setup.designQuestion().intValue(), setup.javaQuestion().intValue())))
                .andExpect(jsonPath("$.evaluations[0].questions[0].score").value(4))
                .andExpect(jsonPath("$.evaluations[0].questions[0].note").value("Covered caching."))
                .andExpect(jsonPath("$.evaluations[0].questions[1].notAsked").value(true))
                .andExpect(content().string(not(containsString("Draft note of Barbara."))));
    }

    @Test
    void neverScoresTheQuestionMarks() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));
        Long evaluation = start(interview, grace);
        save(evaluation, grace, complete(0, "")).andExpect(status().isOk());
        submit(evaluation, grace, 1).andExpect(status().isOk());
        String before = results(interview).andReturn().getResponse().getContentAsString();

        // Very different marks, entered directly, since a submitted evaluation cannot change
        jdbcTemplate.update("""
                insert into evaluation_question (evaluation_id, interview_id, question_id, score, not_asked, note)
                values (?, ?, ?, 1, false, null), (?, ?, ?, 1, false, null)
                """, evaluation, interview, setup.javaQuestion(), evaluation, interview, setup.designQuestion());
        String after = results(interview).andReturn().getResponse().getContentAsString();

        for (String path : List.of("$.overallScore", "$.mandatoryThresholdsMet", "$.competencies",
                "$.evaluations[0].overallScore", "$.evaluations[0].scores")) {
            assertThat(JsonPath.parse(after).read(path, Object.class).toString())
                    .as(path).isEqualTo(JsonPath.parse(before).read(path, Object.class).toString());
        }
        assertThat(JsonPath.parse(after).read("$.evaluations[0].questions[0].score", Integer.class)).isOne();
    }

    private Long start(Long interview, Long user) throws Exception {
        String body = as(post(INTERVIEWS + interview + "/evaluations"), user)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.parse(body).read("$.id", Long.class);
    }

    /** The design question scored 4 with a note, the Java question not asked. */
    private String marksJson() {
        return """
                "questions": [{"questionId": %d, "score": 4, "note": "Covered caching."},
                    {"questionId": %d, "notAsked": true}],
                """.formatted(setup.designQuestion(), setup.javaQuestion());
    }

    private String marks(long version) {
        return "{" + marksJson() + "\"version\": " + version + "}";
    }

    /** Everything a submission needs (Java 4, System Design 3, YES), with the given question marks. */
    private String complete(long version, String questions) {
        return """
                {"recommendation": "YES", "generalFeedback": "Explained the trade-offs.",
                    "scores": [{"competencyId": %d, "score": 4}, {"competencyId": %d, "score": 3}],
                    %s
                    "version": %d}
                """.formatted(setup.java(), setup.design(), questions, version);
    }

    private ResultActions save(Long evaluation, Long user, String body) throws Exception {
        return as(json(put(EVALUATIONS + evaluation), body), user);
    }

    private ResultActions submit(Long evaluation, Long user, long version) throws Exception {
        return as(json(post(EVALUATIONS + evaluation + "/submit"), "{\"version\": " + version + "}"), user);
    }

    private ResultActions results(Long interview) throws Exception {
        return mockMvc.perform(get(INTERVIEWS + interview + "/evaluations").with(user("hr").roles("HR")));
    }

    private ResultActions as(MockHttpServletRequestBuilder request, Long user) throws Exception {
        return mockMvc.perform(request.with(csrf()).with(user(String.valueOf(user)).roles("INTERVIEWER")));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
