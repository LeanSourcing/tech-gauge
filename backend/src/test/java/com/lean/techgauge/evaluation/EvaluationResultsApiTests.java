package com.lean.techgauge.evaluation;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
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

/**
 * HR's view of an interview's evaluations (S1-S4). The interview has Java (60%, mandatory, minimum 3) and System Design
 * (40%). Grace and Barbara disagree; Alan keeps a draft.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class EvaluationResultsApiTests {

    private static final String DRAFT_TEXT = "Draft thoughts nobody else may read.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private EvaluationTestData data;
    private EvaluationTestData.Setup setup;
    private Long grace;
    private Long barbara;
    private Long alan;

    @BeforeEach
    void setUp() {
        data = new EvaluationTestData(jdbcTemplate);
        setup = data.standard();
        grace = setup.grace();
        barbara = setup.barbara();
        alan = data.user("Alan", "Turing", "INTERVIEWER", "HR");
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    @Test
    void showsProgressTheSubmittedEvaluationsAndTheResults() throws Exception {
        Long interview = evaluatedInterview();

        results(interview)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.interviewId").value(interview))
                .andExpect(jsonPath("$.complete").value(false))
                // By name: Hopper, Liskov, Turing
                .andExpect(jsonPath("$.interviewers[*].id").value(contains(
                        grace.intValue(), barbara.intValue(), alan.intValue())))
                .andExpect(jsonPath("$.interviewers[*].progress").value(contains(
                        "SUBMITTED", "SUBMITTED", "IN_PROGRESS")))
                .andExpect(jsonPath("$.interviewers[0].submittedAt").isNotEmpty())
                .andExpect(jsonPath("$.interviewers[2].submittedAt").value(nullValue()))
                // The submitted evaluations in full, each with its own overall score
                .andExpect(jsonPath("$.evaluations[*].interviewer.lastName").value(contains("Hopper", "Liskov")))
                .andExpect(jsonPath("$.evaluations[0].recommendation").value("YES"))
                .andExpect(jsonPath("$.evaluations[1].recommendation").value("NO"))
                .andExpect(jsonPath("$.evaluations[0].generalFeedback").value("Grace's feedback."))
                .andExpect(jsonPath("$.evaluations[0].strengths").value("Grace's strengths."))
                .andExpect(jsonPath("$.evaluations[0].scores[*].score").value(contains(4.0, 2.0)))
                .andExpect(jsonPath("$.evaluations[0].scores[0].evidence").value("Grace's evidence."))
                .andExpect(jsonPath("$.evaluations[0].overallScore").value(3.2))
                .andExpect(jsonPath("$.evaluations[1].overallScore").value(2.8))
                // Each competency: the interviewers' scores, the mean, the disagreement and the threshold
                .andExpect(jsonPath("$.competencies[*].name").value(contains("Java and JVM", "System Design")))
                .andExpect(jsonPath("$.competencies[0].weight").value(60))
                .andExpect(jsonPath("$.competencies[0].minimumScore").value(3))
                .andExpect(jsonPath("$.competencies[0].scores[*].interviewerId").value(contains(
                        grace.intValue(), barbara.intValue())))
                .andExpect(jsonPath("$.competencies[0].scores[*].score").value(contains(4.0, 2.0)))
                .andExpect(jsonPath("$.competencies[0].combinedScore").value(3.0))
                .andExpect(jsonPath("$.competencies[0].interviewersDisagree").value(true))
                .andExpect(jsonPath("$.competencies[0].thresholdMet").value(true))
                .andExpect(jsonPath("$.competencies[0].interviewersBelowMinimum").value(contains(barbara.intValue())))
                .andExpect(jsonPath("$.competencies[1].thresholdMet").value(nullValue()))
                .andExpect(jsonPath("$.competencies[1].interviewersBelowMinimum").value(empty()))
                .andExpect(jsonPath("$.overallScore").value(3.0))
                .andExpect(jsonPath("$.mandatoryThresholdsMet").value(true))
                // Alan's draft: neither shown nor scored
                .andExpect(jsonPath("$.evaluations", hasSize(2)))
                .andExpect(jsonPath("$.competencies[0].scores", hasSize(2)))
                .andExpect(content().string(not(containsString(DRAFT_TEXT))));
    }

    @Test
    void isCompleteOnceEveryInterviewerHasSubmitted() throws Exception {
        Long interview = evaluatedInterview();
        Long alans = JsonPath.parse(as(get("/api/v1/interviews/" + interview + "/evaluations/mine"), alan)
                .andReturn().getResponse().getContentAsString()).read("$.id", Long.class);
        save(alans, alan, 1, 2, "MIXED", 1);
        as(json(post("/api/v1/evaluations/" + alans + "/submit"), "{\"version\": 2}"), alan)
                .andExpect(status().isOk());

        results(interview)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.complete").value(true))
                .andExpect(jsonPath("$.interviewers[*].progress").value(everyItem(is("SUBMITTED"))))
                .andExpect(jsonPath("$.evaluations", hasSize(3)))
                // Java: (4 + 2 + 1) / 3 = 2.33, under the minimum of 3
                .andExpect(jsonPath("$.competencies[0].combinedScore").value(2.33))
                .andExpect(jsonPath("$.competencies[0].thresholdMet").value(false))
                .andExpect(jsonPath("$.competencies[0].interviewersBelowMinimum").value(contains(
                        barbara.intValue(), alan.intValue())))
                .andExpect(jsonPath("$.mandatoryThresholdsMet").value(false))
                // (7/3 × 60 + 8/3 × 40) / 100 = 2.4666... → 2.47
                .andExpect(jsonPath("$.overallScore").value(2.47))
                .andExpect(jsonPath("$.evaluations[*].recommendation").value(contains("YES", "NO", "MIXED")));
    }

    @Test
    void listsEveryInterviewerAsNotStartedBeforeAnyEvaluation() throws Exception {
        Long interview = data.interview(setup, "SCHEDULED", List.of(grace, barbara));

        results(interview)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.complete").value(false))
                .andExpect(jsonPath("$.interviewers[*].progress").value(contains("NOT_STARTED", "NOT_STARTED")))
                .andExpect(jsonPath("$.evaluations").value(empty()))
                .andExpect(jsonPath("$.competencies[*].combinedScore").value(contains(nullValue(), nullValue())))
                .andExpect(jsonPath("$.overallScore").value(nullValue()))
                .andExpect(jsonPath("$.mandatoryThresholdsMet").value(nullValue()));
        Long draft = data.interview(setup, "DRAFT", List.of());
        results(draft)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.interviewers").value(empty()))
                .andExpect(jsonPath("$.complete").value(false));
    }

    @Test
    void keepsWhatWasSubmittedForACancelledInterview() throws Exception {
        Long interview = evaluatedInterview();
        data.setInterviewStatus(interview, "CANCELLED");

        results(interview)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.evaluations", hasSize(2)))
                .andExpect(jsonPath("$.overallScore").value(3.0));
    }

    @Test
    void reportsOnlyDraftsAsInProgressWithoutResults() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace));
        Long draft = start(interview, grace);
        save(draft, grace, 5, 5, "STRONG_YES", 0);

        results(interview)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.complete").value(false))
                .andExpect(jsonPath("$.interviewers[0].progress").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.evaluations").value(empty()))
                .andExpect(jsonPath("$.competencies[*].scores[*]").value(empty()))
                .andExpect(jsonPath("$.overallScore").value(nullValue()))
                .andExpect(jsonPath("$.mandatoryThresholdsMet").value(nullValue()))
                .andExpect(content().string(not(containsString("Grace's feedback."))));
    }

    @Test
    void usesOnlyTheEvaluationsOfTheRequestedInterview() throws Exception {
        Long interview = evaluatedInterview();
        Long other = data.interview(setup, "IN_PROGRESS", List.of(grace));
        Long elsewhere = start(other, grace);
        save(elsewhere, grace, 1, 1, "STRONG_NO", 0);
        as(json(post("/api/v1/evaluations/" + elsewhere + "/submit"), "{\"version\": 1}"), grace)
                .andExpect(status().isOk());

        results(interview)
                .andExpect(jsonPath("$.evaluations", hasSize(2)))
                .andExpect(jsonPath("$.competencies[0].scores[*].score").value(contains(4.0, 2.0)))
                .andExpect(jsonPath("$.overallScore").value(3.0));
        results(other)
                .andExpect(jsonPath("$.complete").value(true))
                .andExpect(jsonPath("$.overallScore").value(1.0))
                .andExpect(jsonPath("$.mandatoryThresholdsMet").value(false));
    }

    @Test
    void reportsAnUnknownInterview() throws Exception {
        results(999999L)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Interview 999999 was not found."));
    }

    @ParameterizedTest
    @ValueSource(strings = {"INTERVIEWER", "TECHNICAL_ADMIN", "HIRING_MANAGER"})
    void isOnlyForHr(String role) throws Exception {
        Long interview = evaluatedInterview();

        mockMvc.perform(get("/api/v1/interviews/" + interview + "/evaluations")
                        .with(user(String.valueOf(grace)).roles(role)))
                .andExpect(status().isForbidden())
                .andExpect(content().string(not(containsString("Grace's feedback."))));
        mockMvc.perform(get("/api/v1/interviews/" + interview + "/evaluations"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void dependsOnTheHrRoleNotOnBeingAnInterviewer() throws Exception {
        Long interview = evaluatedInterview();

        // Alan has both roles: the HR role gives the results; being an interviewer of the interview does not
        mockMvc.perform(get("/api/v1/interviews/" + interview + "/evaluations")
                        .with(user(String.valueOf(alan)).roles("INTERVIEWER", "HR")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/interviews/" + interview + "/evaluations")
                        .with(user(String.valueOf(barbara)).roles("INTERVIEWER")))
                .andExpect(status().isForbidden());
    }

    /**
     * An in-progress interview with Grace (Java 4, System Design 2, YES) and Barbara (2 and 4, NO) submitted, and
     * Alan's draft, fully scored (5 and 5, STRONG_YES) but not submitted.
     */
    private Long evaluatedInterview() throws Exception {
        Long interview = data.interview(setup, "IN_PROGRESS", List.of(grace, barbara, alan));
        for (Object[] evaluation : List.of(new Object[] {grace, 4, 2, "YES"}, new Object[] {barbara, 2, 4, "NO"})) {
            Long user = (Long) evaluation[0];
            Long id = start(interview, user);
            save(id, user, (int) evaluation[1], (int) evaluation[2], (String) evaluation[3], 0);
            as(json(post("/api/v1/evaluations/" + id + "/submit"), "{\"version\": 1}"), user)
                    .andExpect(status().isOk());
        }
        Long alans = start(interview, alan);
        as(json(put("/api/v1/evaluations/" + alans), """
                {"recommendation": "STRONG_YES", "generalFeedback": "%s", "scores": [
                    {"competencyId": %d, "score": 5}, {"competencyId": %d, "score": 5}], "version": 0}
                """.formatted(DRAFT_TEXT, setup.java(), setup.design())), alan).andExpect(status().isOk());
        return interview;
    }

    private Long start(Long interview, Long user) throws Exception {
        String body = as(post("/api/v1/interviews/" + interview + "/evaluations"), user)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.parse(body).read("$.id", Long.class);
    }

    private void save(Long evaluation, Long user, int java, int design, String recommendation, long version)
            throws Exception {
        String name = user.equals(grace) ? "Grace" : user.equals(barbara) ? "Barbara" : "Alan";
        as(json(put("/api/v1/evaluations/" + evaluation), """
                {"recommendation": "%s", "generalFeedback": "%s's feedback.", "strengths": "%s's strengths.",
                    "scores": [{"competencyId": %d, "score": %d, "evidence": "%s's evidence."},
                        {"competencyId": %d, "score": %d}],
                    "version": %d}
                """.formatted(recommendation, name, name, setup.java(), java, name, setup.design(), design,
                version)), user).andExpect(status().isOk());
    }

    private ResultActions results(Long interview) throws Exception {
        return mockMvc.perform(get("/api/v1/interviews/" + interview + "/evaluations")
                .with(user("hr").roles("HR")));
    }

    private ResultActions as(MockHttpServletRequestBuilder request, Long user) throws Exception {
        return mockMvc.perform(request.with(csrf()).with(user(String.valueOf(user)).roles("INTERVIEWER")));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
