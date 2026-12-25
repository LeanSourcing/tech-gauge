package com.lean.techgauge.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lean.techgauge.TestcontainersConfiguration;
import com.lean.techgauge.audit.AuditEntries;
import com.lean.techgauge.common.ConflictException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class EvaluationApiTests {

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

    // Authentication and authorization

    @Test
    void rejectsUnauthenticatedRequests() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));
        Long evaluation = start(interview, grace);
        for (MockHttpServletRequestBuilder request : requests(interview, evaluation)) {
            mockMvc.perform(request.with(csrf()))
                    .andExpect(status().isUnauthorized())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"HR", "TECHNICAL_ADMIN", "HIRING_MANAGER"})
    void rejectsUsersWithoutTheInterviewerRole(String role) throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));
        Long evaluation = start(interview, grace);
        save(evaluation, grace, complete(0)).andExpect(status().isOk());
        for (MockHttpServletRequestBuilder request : requests(interview, evaluation)) {
            mockMvc.perform(request.with(csrf()).with(user(String.valueOf(grace)).roles(role)))
                    .andExpect(status().isForbidden())
                    .andExpect(content().string(not(containsString("Explained the trade-offs"))));
        }
        assertThat(jdbcTemplate.queryForObject("select count(*) from evaluation", Integer.class)).isOne();
    }

    @Test
    void refusesACallerWhoIsNotIdentifiedByAUserId() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));
        mockMvc.perform(post(INTERVIEWS + interview + "/evaluations").with(csrf())
                        .with(user("interviewer").roles("INTERVIEWER")))
                .andExpect(status().isForbidden());
    }

    // Starting

    @ParameterizedTest
    @ValueSource(strings = {"IN_PROGRESS", "COMPLETED"})
    void startsAnEmptyDraftWithEveryCompetencyOfTheInterview(String interviewStatus) throws Exception {
        Long interview = data.interview(setup, interviewStatus, List.of(grace, barbara));

        String body = as(post(INTERVIEWS + interview + "/evaluations"), grace)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.interviewId").value(interview))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.recommendation").value(nullValue()))
                .andExpect(jsonPath("$.generalFeedback").value(nullValue()))
                .andExpect(jsonPath("$.scores[*].competencyId").value(contains(
                        setup.java().intValue(), setup.design().intValue())))
                .andExpect(jsonPath("$.scores[0].score").value(nullValue()))
                .andExpect(jsonPath("$.submittedAt").value(nullValue()))
                .andExpect(jsonPath("$.version").value(0))
                .andReturn().getResponse().getContentAsString();
        Long id = JsonPath.parse(body).read("$.id", Long.class);
        as(get(INTERVIEWS + interview + "/evaluations/mine"), grace)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));
        as(get(EVALUATIONS + id), grace).andExpect(status().isOk());
        assertThat(jdbcTemplate.queryForObject("select interviewer_user_id from evaluation where id = ?", Long.class,
                id)).isEqualTo(grace);
    }

    @Test
    void returnsTheLocationOfTheNewEvaluation() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));
        as(post(INTERVIEWS + interview + "/evaluations"), grace)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString(EVALUATIONS)));
    }

    @Test
    void startsOnlyOnceForEachInterviewer() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace, barbara));
        start(interview, grace);

        as(post(INTERVIEWS + interview + "/evaluations"), grace)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("You have already started an evaluation of this interview."));
        // Each interviewer has their own
        start(interview, barbara);
        assertThat(jdbcTemplate.queryForObject("select count(*) from evaluation", Integer.class)).isEqualTo(2);
    }

    @Test
    void startsOnlyOnceTheInterviewIsInProgress() throws Exception {
        Long interview = data.interview(setup, "SCHEDULED", List.of(grace));

        as(post(INTERVIEWS + interview + "/evaluations"), grace)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("An evaluation can be started once the interview is in progress."));
        as(get(INTERVIEWS + interview + "/evaluations/mine"), grace).andExpect(status().isNoContent());
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRAFT", "CANCELLED"})
    void treatsInterviewsInterviewersDoNotSeeAsNotFound(String interviewStatus) throws Exception {
        Long interview = data.interview(setup, interviewStatus, List.of(grace));

        as(post(INTERVIEWS + interview + "/evaluations"), grace)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Interview %d was not found.".formatted(interview)));
        as(get(INTERVIEWS + interview + "/evaluations/mine"), grace).andExpect(status().isNotFound());
        assertThat(jdbcTemplate.queryForObject("select count(*) from evaluation", Integer.class)).isZero();
    }

    @Test
    void treatsAnInterviewTheCallerIsNotAssignedToAsNotFound() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(barbara));

        as(post(INTERVIEWS + interview + "/evaluations"), grace).andExpect(status().isNotFound());
        as(get(INTERVIEWS + interview + "/evaluations/mine"), grace).andExpect(status().isNotFound());
        as(post(INTERVIEWS + "999999/evaluations"), grace).andExpect(status().isNotFound());
    }

    // Reading

    @Test
    void neverShowsAnotherInterviewersEvaluation() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace, barbara));
        Long evaluation = start(interview, grace);
        save(evaluation, grace, complete(0)).andExpect(status().isOk());

        as(get(EVALUATIONS + evaluation), barbara)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Evaluation %d was not found.".formatted(evaluation)))
                .andExpect(content().string(not(containsString("Explained the trade-offs"))));
        as(get(INTERVIEWS + interview + "/evaluations/mine"), barbara).andExpect(status().isNoContent());
        save(evaluation, barbara, complete(1)).andExpect(status().isNotFound());
        as(json(post(EVALUATIONS + evaluation + "/submit"), "{\"version\": 1}"), barbara)
                .andExpect(status().isNotFound());
        as(get(EVALUATIONS + "999999"), grace).andExpect(status().isNotFound());
    }

    @Test
    void hidesTheEvaluationOfACancelledInterviewAndKeepsIt() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));
        Long evaluation = start(interview, grace);
        data.setInterviewStatus(interview, "CANCELLED");

        as(get(EVALUATIONS + evaluation), grace).andExpect(status().isNotFound());
        save(evaluation, grace, complete(0)).andExpect(status().isNotFound());
        as(json(post(EVALUATIONS + evaluation + "/submit"), "{\"version\": 0}"), grace)
                .andExpect(status().isNotFound());
        assertThat(jdbcTemplate.queryForObject("select status from evaluation where id = ?", String.class,
                evaluation)).isEqualTo("DRAFT");
    }

    // Saving a draft

    @Test
    void savesAnIncompleteDraftAndClearsBlankTexts() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));
        Long evaluation = start(interview, grace);

        save(evaluation, grace, """
                {"generalFeedback": "  Good start.\\n  ", "strengths": " \\n ", "scores": [
                    {"competencyId": %d, "evidence": "Knew the memory model."}
                ], "version": 0}
                """.formatted(setup.design()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.recommendation").value(nullValue()))
                .andExpect(jsonPath("$.generalFeedback").value("Good start."))
                .andExpect(jsonPath("$.strengths").value(nullValue()))
                .andExpect(jsonPath("$.scores[*].competencyId").value(contains(
                        setup.java().intValue(), setup.design().intValue())))
                .andExpect(jsonPath("$.scores[0].score").value(nullValue()))
                .andExpect(jsonPath("$.scores[0].evidence").value(nullValue()))
                .andExpect(jsonPath("$.scores[1].score").value(nullValue()))
                .andExpect(jsonPath("$.scores[1].evidence").value("Knew the memory model."))
                .andExpect(jsonPath("$.version").value(1));
        assertThat(jdbcTemplate.queryForObject("select count(*) from evaluation_score", Integer.class)).isOne();
    }

    @Test
    void replacesTheWholeDraft() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));
        Long evaluation = start(interview, grace);
        save(evaluation, grace, complete(0)).andExpect(status().isOk());

        save(evaluation, grace, """
                {"scores": [{"competencyId": %d, "score": 2}], "version": 1}
                """.formatted(setup.design()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendation").value(nullValue()))
                .andExpect(jsonPath("$.generalFeedback").value(nullValue()))
                .andExpect(jsonPath("$.weaknesses").value(nullValue()))
                .andExpect(jsonPath("$.scores[0].score").value(nullValue()))
                .andExpect(jsonPath("$.scores[1].score").value(2))
                .andExpect(jsonPath("$.scores[1].evidence").value(nullValue()))
                .andExpect(jsonPath("$.version").value(2));
        assertThat(jdbcTemplate.queryForObject("select count(*) from evaluation_score", Integer.class)).isOne();
    }

    @Test
    void keepsTheVersionWhenTheSameContentIsSavedAgain() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));
        Long evaluation = start(interview, grace);
        save(evaluation, grace, complete(0)).andExpect(status().isOk());

        // The same content, with the scores in another order and spaces around the feedback
        save(evaluation, grace, """
                {"recommendation": "YES", "generalFeedback": " Explained the trade-offs. ",
                    "strengths": "Clear reasoning.", "weaknesses": "Little cloud experience.",
                    "scores": [{"competencyId": %d, "score": 3},
                        {"competencyId": %d, "score": 4, "evidence": "Knew the memory model."}],
                    "version": 1}
                """.formatted(setup.design(), setup.java()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1));
        save(evaluation, grace, complete(0)).andExpect(status().isConflict());
    }

    @Test
    void savesADraftAfterTheInterviewIsCompleted() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));
        Long evaluation = start(interview, grace);
        data.setInterviewStatus(interview, "COMPLETED");

        save(evaluation, grace, complete(0))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1));
        // Not reachable through the API (no status goes back); checks the rule itself
        data.setInterviewStatus(interview, "SCHEDULED");
        save(evaluation, grace, complete(1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "An evaluation can be changed only while the interview is in progress or completed."));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "{\"score\": 0}                 | scores[0].score",
            "{\"score\": 6}                 | scores[0].score",
            "{\"score\": 3, \"evidence\": \"\\u0007\"} | scores[0].evidence"
    })
    void rejectsInvalidScores(String item, String field) throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));
        Long evaluation = start(interview, grace);
        String withCompetency = item.replace("{", "{\"competencyId\": %d, ".formatted(setup.java()));

        save(evaluation, grace, "{\"scores\": [" + withCompetency + "], \"version\": 0}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value(field));
    }

    @Test
    void rejectsCompetenciesThatAreNotTheInterviewsOrListedTwice() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));
        Long evaluation = start(interview, grace);
        Long other = data.competency("Leadership", "LEADERSHIP");

        save(evaluation, grace, """
                {"scores": [{"competencyId": %d, "score": 3}, {"competencyId": %d, "score": 4},
                    {"competencyId": %d, "score": 2}], "version": 0}
                """.formatted(setup.java(), other, setup.java()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains(
                        "scores[1].competencyId", "scores[2].competencyId")))
                .andExpect(jsonPath("$.errors[*].message").value(contains(
                        "does not refer to a competency of the interview", "is listed more than once")));
        save(evaluation, grace, "{\"scores\": [null], \"version\": 0}").andExpect(status().isBadRequest());
        save(evaluation, grace, "{\"scores\": [{\"score\": 3}], \"version\": 0}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("scores[0].competencyId"));
    }

    @Test
    void rejectsTextsThatAreTooLongOrInvalid() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));
        Long evaluation = start(interview, grace);

        save(evaluation, grace, "{\"generalFeedback\": \"%s\", \"strengths\": \"%s\", \"weaknesses\": \"a\\u0000\", \"version\": 0}"
                .formatted("x".repeat(4001), "x".repeat(2001)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(containsInAnyOrder(
                        "generalFeedback", "strengths", "weaknesses")));
        save(evaluation, grace, "{\"generalFeedback\": \"%s\", \"recommendation\": \"MAYBE\", \"version\": 0}"
                .formatted("x".repeat(4000)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("recommendation"));
        save(evaluation, grace, "{\"generalFeedback\": \"Tabs\\tand\\nline breaks.\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("version"));
        save(evaluation, grace, "{\"generalFeedback\": \"Tabs\\tand\\nline breaks.\", \"version\": 0}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generalFeedback").value("Tabs\tand\nline breaks."));
    }

    @Test
    void rejectsAStaleVersion() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));
        Long evaluation = start(interview, grace);
        save(evaluation, grace, complete(0)).andExpect(status().isOk());

        save(evaluation, grace, complete(0))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value(ConflictException.STALE_VERSION_TYPE.toString()));
        as(json(post(EVALUATIONS + evaluation + "/submit"), "{\"version\": 0}"), grace)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value(ConflictException.STALE_VERSION_TYPE.toString()));
        as(json(post(EVALUATIONS + evaluation + "/submit"), "{}"), grace)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("version"));
    }

    // Submitting

    @Test
    void namesWhatIsMissingBeforeSubmitting() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));
        Long evaluation = start(interview, grace);
        save(evaluation, grace, """
                {"scores": [{"competencyId": %d, "score": 4}, {"competencyId": %d, "evidence": "Some."}],
                    "version": 0}
                """.formatted(setup.java(), setup.design())).andExpect(status().isOk());

        as(json(post(EVALUATIONS + evaluation + "/submit"), "{\"version\": 1}"), grace)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Before it can be submitted, the evaluation needs a score for "
                        + "every competency, from at least one scored question where it has questions (1 missing), "
                        + "a recommendation, general feedback. Save them first."));
        assertThat(jdbcTemplate.queryForObject("select status from evaluation where id = ?", String.class,
                evaluation)).isEqualTo("DRAFT");
    }

    @Test
    void keepsTheDraftWhenItsAuditEntryCannotBeWritten() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));
        Long evaluation = start(interview, grace);
        save(evaluation, grace, complete(0)).andExpect(status().isOk());
        AuditEntries.refuseAction(jdbcTemplate, "EVALUATION_SUBMITTED", () ->
                as(json(post(EVALUATIONS + evaluation + "/submit"), "{\"version\": 1}"), grace)
                        .andExpect(status().isInternalServerError()));

        // The submission and its entry are one transaction (AUD A3)
        assertThat(jdbcTemplate.queryForObject("select status || ':' || version from evaluation where id = ?",
                String.class, evaluation)).isEqualTo("DRAFT:1");
        assertThat(new AuditEntries(jdbcTemplate).all()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"IN_PROGRESS", "COMPLETED"})
    void submitsACompleteEvaluationAndMakesItFinal(String interviewStatus) throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));
        Long evaluation = start(interview, grace);
        save(evaluation, grace, complete(0)).andExpect(status().isOk());
        data.setInterviewStatus(interview, interviewStatus);

        as(json(post(EVALUATIONS + evaluation + "/submit"), "{\"version\": 1}"), grace)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.submittedAt").isNotEmpty())
                .andExpect(jsonPath("$.recommendation").value("YES"))
                .andExpect(jsonPath("$.scores[*].score").value(contains(4.0, 3.0)))
                .andExpect(jsonPath("$.version").value(2));

        save(evaluation, grace, complete(2))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A submitted evaluation cannot be changed."));
        as(json(post(EVALUATIONS + evaluation + "/submit"), "{\"version\": 2}"), grace)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A submitted evaluation cannot be changed."));
        as(get(EVALUATIONS + evaluation), grace)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.generalFeedback").value("Explained the trade-offs."));
        // Submitting never changes the interview
        assertThat(data.interviewStatus(interview)).isEqualTo(interviewStatus);
        // Audited once by the interviewer: starting, saving and the refused second submission are not (AUD A6)
        AuditEntries.Entry entry = new AuditEntries(jdbcTemplate).single();
        assertThat(entry.actorUserId()).isEqualTo(grace);
        assertThat(entry.action()).isEqualTo("EVALUATION_SUBMITTED");
        assertThat(entry.entityType()).isEqualTo("EVALUATION");
        assertThat(entry.entityId()).isEqualTo(evaluation);
        assertThat(entry.details()).isEqualTo(Map.of("interviewId", interview.intValue()));
    }

    @Test
    void submitsOneInterviewersEvaluationIndependentlyOfTheOther() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace, barbara));
        Long graces = start(interview, grace);
        Long barbaras = start(interview, barbara);
        save(graces, grace, complete(0)).andExpect(status().isOk());
        as(json(post(EVALUATIONS + graces + "/submit"), "{\"version\": 1}"), grace).andExpect(status().isOk());

        as(get(EVALUATIONS + barbaras), barbara)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.scores[0].score").value(nullValue()));
    }

    private Long start(Long interview, Long user) throws Exception {
        String body = as(post(INTERVIEWS + interview + "/evaluations"), user)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.parse(body).read("$.id", Long.class);
    }

    /** Every field filled: Java 4, System Design 3, YES. */
    private String complete(long version) {
        return """
                {"recommendation": "YES", "generalFeedback": "Explained the trade-offs.",
                    "strengths": "Clear reasoning.", "weaknesses": "Little cloud experience.",
                    "scores": [{"competencyId": %d, "score": 4, "evidence": "Knew the memory model."},
                        {"competencyId": %d, "score": 3}],
                    "version": %d}
                """.formatted(setup.java(), setup.design(), version);
    }

    private ResultActions save(Long evaluation, Long user, String body) throws Exception {
        return as(json(put(EVALUATIONS + evaluation), body), user);
    }

    private List<MockHttpServletRequestBuilder> requests(Long interview, Long evaluation) {
        return List.of(
                post(INTERVIEWS + interview + "/evaluations"),
                get(INTERVIEWS + interview + "/evaluations/mine"),
                get(EVALUATIONS + evaluation),
                json(put(EVALUATIONS + evaluation), complete(1)),
                json(post(EVALUATIONS + evaluation + "/submit"), "{\"version\": 1}"));
    }

    private ResultActions as(MockHttpServletRequestBuilder request, Long user) throws Exception {
        return mockMvc.perform(request.with(csrf()).with(interviewer(user)));
    }

    private static RequestPostProcessor interviewer(Long user) {
        return user(String.valueOf(user)).roles("INTERVIEWER");
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
