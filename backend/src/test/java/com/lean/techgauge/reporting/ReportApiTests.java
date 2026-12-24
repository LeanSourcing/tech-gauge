package com.lean.techgauge.reporting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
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
import com.lean.techgauge.evaluation.EvaluationResultsLookup;
import com.lean.techgauge.evaluation.EvaluationResultsResponse;
import com.lean.techgauge.evaluation.EvaluationTestData;
import com.lean.techgauge.evaluation.QuestionAssessmentResponse;
import com.lean.techgauge.evaluation.SubmittedEvaluationResponse;
import jakarta.persistence.EntityManagerFactory;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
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
 * The interview report (Step 43, RPT P1-P5). The interview has Java (60%, mandatory, minimum 3) and System Design (40%),
 * a question of each (design first); Grace and Barbara submit and disagree, Alan keeps a draft.
 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ReportApiTests {

    private static final String DRAFT_TEXT = "Draft thoughts nobody else may read.";
    private static final String NOTE = "Grace's private question note.";
    private static final String QUESTION_TEXT = "Confidential question text.";
    private static final String EXPECTED_ANSWER = "Confidential expected answer.";
    private static final String RUBRIC = "Confidential rubric level.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private EvaluationResultsLookup resultsLookup;

    private EvaluationTestData data;
    private EvaluationTestData.Setup setup;
    private Long hr;
    private Long hana;
    private Long otto;
    private Long alan;

    @BeforeEach
    void setUp() {
        data = new EvaluationTestData(jdbcTemplate);
        setup = data.standard();
        hr = data.user("Helen", "Ross", "HR");
        hana = data.user("Hana", "Lee", "HIRING_MANAGER");
        otto = data.user("Otto", "Brandt", "HIRING_MANAGER");
        alan = data.user("Alan", "Turing", "INTERVIEWER");
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    @Test
    void hrReadsTheReportOfACompletedInterview() throws Exception {
        Long interview = completedInterview();

        asHr(get(report(interview)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.interviewId").value(interview))
                // The header: candidate, role and seniority, the copied template, time and duration
                .andExpect(jsonPath("$.candidate.fullName").value("Ada Lovelace"))
                .andExpect(jsonPath("$.engineeringRole.name").value("Senior Software Developer"))
                .andExpect(jsonPath("$.engineeringRole.seniorityLevel").value("Senior"))
                .andExpect(jsonPath("$.templateName").value("Senior Developer"))
                .andExpect(jsonPath("$.templateVersion").value(1))
                .andExpect(jsonPath("$.scheduledAt").isNotEmpty())
                .andExpect(jsonPath("$.durationMinutes").value(60))
                // Provisional: Alan has not submitted; every interviewer by name, as HR's view orders them
                .andExpect(jsonPath("$.complete").value(false))
                .andExpect(jsonPath("$.interviewers[*].lastName").value(contains("Hopper", "Liskov", "Turing")))
                .andExpect(jsonPath("$.interviewers[*].progress").value(contains(
                        "SUBMITTED", "SUBMITTED", "IN_PROGRESS")))
                // The results, calculated from the question scores as for HR
                .andExpect(jsonPath("$.competencies[*].name").value(contains("Java and JVM", "System Design")))
                .andExpect(jsonPath("$.competencies[0].weight").value(60))
                .andExpect(jsonPath("$.competencies[0].scores[*].score").value(contains(4.0, 2.0)))
                .andExpect(jsonPath("$.competencies[0].combinedScore").value(3.0))
                .andExpect(jsonPath("$.competencies[0].interviewersDisagree").value(true))
                .andExpect(jsonPath("$.competencies[0].thresholdMet").value(true))
                .andExpect(jsonPath("$.competencies[0].interviewersBelowMinimum").value(contains(
                        setup.barbara().intValue())))
                .andExpect(jsonPath("$.overallScore").value(3.0))
                .andExpect(jsonPath("$.mandatoryThresholdsMet").value(true))
                // Each submitted evaluation in full, its questions by place and title
                .andExpect(jsonPath("$.evaluations", hasSize(2)))
                .andExpect(jsonPath("$.evaluations[0].interviewer.lastName").value("Hopper"))
                .andExpect(jsonPath("$.evaluations[0].recommendation").value("YES"))
                .andExpect(jsonPath("$.evaluations[1].recommendation").value("NO"))
                .andExpect(jsonPath("$.evaluations[0].generalFeedback").value("Grace's feedback."))
                .andExpect(jsonPath("$.evaluations[0].strengths").value("Grace's strengths."))
                .andExpect(jsonPath("$.evaluations[0].weaknesses").value("Grace's weaknesses."))
                .andExpect(jsonPath("$.evaluations[0].scores[0].evidence").value("Grace's evidence."))
                .andExpect(jsonPath("$.evaluations[0].overallScore").value(3.2))
                .andExpect(jsonPath("$.evaluations[0].submittedAt").isNotEmpty())
                .andExpect(jsonPath("$.evaluations[0].questions[*].number").value(contains(1, 2)))
                .andExpect(jsonPath("$.evaluations[0].questions[*].title").value(contains(
                        "Design a URL shortener", "Garbage collection")))
                .andExpect(jsonPath("$.evaluations[0].questions[*].score").value(contains(2, 4)))
                .andExpect(jsonPath("$.evaluations[0].questions[*].notAsked").value(contains(false, false)))
                // Never the notes, a draft, the question's content or the candidate's contact details (P2)
                .andExpect(jsonPath("$.evaluations[0].questions[0].note").doesNotExist())
                .andExpect(content().string(not(containsString(NOTE))))
                .andExpect(content().string(not(containsString(DRAFT_TEXT))))
                .andExpect(content().string(not(containsString(QUESTION_TEXT))))
                .andExpect(content().string(not(containsString(EXPECTED_ANSWER))))
                .andExpect(content().string(not(containsString(RUBRIC))))
                .andExpect(content().string(not(containsString("ada@example.com"))));
    }

    @Test
    void anAssignedHiringManagerReadsTheSameReport() throws Exception {
        Long interview = completedInterview();
        assign(interview, hana);

        String asHr = asHr(get(report(interview))).andReturn().getResponse().getContentAsString();
        asHiringManager(get(report(interview)), hana)
                .andExpect(status().isOk())
                .andExpect(content().json(asHr, true));
    }

    @Test
    void anotherHiringManagerFindsNothing() throws Exception {
        Long interview = completedInterview();
        assign(interview, hana);

        asHiringManager(get(report(interview)), otto).andExpect(status().isNotFound());
        // Nor for an interview without a report: its existence is not revealed
        Long running = data.interview(setup, "IN_PROGRESS", List.of(setup.grace()));
        asHiringManager(get(report(running)), otto).andExpect(status().isNotFound());
    }

    @Test
    void aHiringManagerWhoIsNoLongerAssignedFindsNothing() throws Exception {
        Long interview = completedInterview();
        assign(interview, hana);
        assign(interview);

        asHiringManager(get(report(interview)), hana).andExpect(status().isNotFound());
    }

    @Test
    void interviewingDoesNotLetAHiringManagerReadTheReport() throws Exception {
        Long ivy = data.user("Ivy", "Novak", "HIRING_MANAGER", "INTERVIEWER");
        Long interview = data.interview(setup, "COMPLETED", List.of(ivy));

        // Ivy interviewed, but HR did not assign her as a hiring manager
        mockMvc.perform(get(report(interview)).with(user(String.valueOf(ivy)).roles("HIRING_MANAGER", "INTERVIEWER")))
                .andExpect(status().isNotFound());
        assign(interview, ivy);
        mockMvc.perform(get(report(interview)).with(user(String.valueOf(ivy)).roles("HIRING_MANAGER", "INTERVIEWER")))
                .andExpect(status().isOk());
    }

    @Test
    void theResultsLookupKeepsTheQuestionNotesInTheEvaluationModule() throws Exception {
        Long interview = completedInterview();

        EvaluationResultsResponse results = resultsLookup.resultsWithoutNotes(interview);

        assertThat(results.evaluations()).hasSize(2);
        assertThat(results.evaluations()).flatMap(SubmittedEvaluationResponse::questions)
                .extracting(QuestionAssessmentResponse::note)
                .containsOnlyNulls();
        // The scores stay
        assertThat(results.evaluations().getFirst().questions()).extracting(QuestionAssessmentResponse::score)
                .containsExactly(2, 4);
    }

    @Test
    void interviewersAndTechnicalAdministratorsCannotReadReports() throws Exception {
        Long interview = completedInterview();

        mockMvc.perform(get(report(interview)).with(user(String.valueOf(setup.grace())).roles("INTERVIEWER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(report(interview)).with(user("9999").roles("TECHNICAL_ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(report(interview))).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRAFT", "SCHEDULED", "IN_PROGRESS", "CANCELLED"})
    void onlyACompletedInterviewHasAReport(String status) throws Exception {
        Long interview = data.interview(setup, status, List.of(setup.grace()));
        // Directly: a cancelled interview's hiring managers cannot be changed through the API
        jdbcTemplate.update("insert into interview_hiring_manager (interview_id, user_id) values (?, ?)", interview,
                hana);

        for (ResultActions result : List.of(asHr(get(report(interview))),
                asHiringManager(get(report(interview)), hana))) {
            result.andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail").value("The report is available once the interview is completed."));
        }
    }

    @Test
    void anUnknownInterviewHasNoReport() throws Exception {
        asHr(get(report(999_999L))).andExpect(status().isNotFound());
    }

    @Test
    void aReportWithoutSubmittedEvaluationsHasNoResults() throws Exception {
        Long interview = data.interviewWithQuestions(setup, "COMPLETED", List.of(setup.grace()));

        asHr(get(report(interview)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.complete").value(false))
                .andExpect(jsonPath("$.interviewers[*].progress").value(contains("NOT_STARTED")))
                .andExpect(jsonPath("$.interviewers[0].submittedAt").value(nullValue()))
                .andExpect(jsonPath("$.evaluations", hasSize(0)))
                .andExpect(jsonPath("$.overallScore").value(nullValue()))
                .andExpect(jsonPath("$.mandatoryThresholdsMet").value(nullValue()));
    }

    @Test
    void listsAHiringManagersCompletedInterviewsNewestFirst() throws Exception {
        Long older = completedInterview();
        jdbcTemplate.update("update interview set scheduled_at = now() - interval '10 days' where id = ?", older);
        Long newer = data.interview(setup, "COMPLETED", List.of(setup.grace()));
        Long running = data.interview(setup, "IN_PROGRESS", List.of(setup.grace()));
        Long notHanas = data.interview(setup, "COMPLETED", List.of(setup.grace()));
        assign(older, hana);
        assign(newer, hana);
        assign(running, hana);
        assign(notHanas, otto);

        asHiringManager(get("/api/v1/reports"), hana)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].interviewId").value(contains(newer.intValue(), older.intValue())))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].candidate.fullName").value("Ada Lovelace"))
                .andExpect(jsonPath("$.content[0].engineeringRole.name").value("Senior Software Developer"))
                .andExpect(jsonPath("$.content[0].engineeringRole.seniorityLevel").value("Senior"))
                .andExpect(jsonPath("$.content[0].templateName").value("Senior Developer"))
                .andExpect(jsonPath("$.content[*].interviewers").value(contains(1, 3)))
                .andExpect(jsonPath("$.content[*].submittedEvaluations").value(contains(0, 2)));
        asHiringManager(get("/api/v1/reports?direction=ASC"), hana)
                .andExpect(jsonPath("$.content[*].interviewId").value(contains(older.intValue(), newer.intValue())));
        asHiringManager(get("/api/v1/reports?sort=createdAt"), hana)
                .andExpect(status().isBadRequest());
        asHiringManager(get("/api/v1/reports?size=1&page=1"), hana)
                .andExpect(jsonPath("$.content[*].interviewId").value(contains(older.intValue())));
    }

    @Test
    void onlyHiringManagersHaveAListOfReports() throws Exception {
        mockMvc.perform(get("/api/v1/reports").with(user(String.valueOf(hr)).roles("HR")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/reports").with(user(String.valueOf(alan)).roles("INTERVIEWER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void readsAReportWithAsManyQueriesForMoreEvaluations() throws Exception {
        Long interview = completedInterview();
        assign(interview, hana);
        long withTwo = statementsFor(get(report(interview)));
        // Alan submits too, in the completed interview
        Long alans = JsonPath.parse(as(get("/api/v1/interviews/" + interview + "/evaluations/mine"), alan)
                .andReturn().getResponse().getContentAsString()).read("$.id", Long.class);
        as(json(put("/api/v1/evaluations/" + alans), """
                {"recommendation": "MIXED", "generalFeedback": "Alan's feedback.",
                    "scores": [{"competencyId": %d}, {"competencyId": %d}],
                    "questions": [{"questionId": %d, "score": 3, "notAsked": false},
                        {"questionId": %d, "score": 5, "notAsked": false}],
                    "version": 1}
                """.formatted(setup.java(), setup.design(), setup.javaQuestion(), setup.designQuestion())), alan)
                .andExpect(status().isOk());
        as(json(post("/api/v1/evaluations/" + alans + "/submit"), "{\"version\": 2}"), alan)
                .andExpect(status().isOk());

        assertThat(statementsFor(get(report(interview)))).isEqualTo(withTwo);
        asHiringManager(get(report(interview)), hana).andExpect(jsonPath("$.complete").value(true));
    }

    @Test
    void listsAPageOfReportsWithAsManyQueriesForMoreInterviews() throws Exception {
        assign(data.interview(setup, "COMPLETED", List.of(setup.grace())), hana);
        long withOne = statementsFor(get("/api/v1/reports"));
        for (int count = 0; count < 3; count++) {
            assign(data.interview(setup, "COMPLETED", List.of(setup.grace(), setup.barbara())), hana);
        }

        assertThat(statementsFor(get("/api/v1/reports"))).isEqualTo(withOne);
    }

    /** The statements one request of the hiring manager Hana prepares. */
    private long statementsFor(MockHttpServletRequestBuilder request) throws Exception {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        asHiringManager(request, hana).andExpect(status().isOk());
        return statistics.getPrepareStatementCount();
    }

    /** Completed, with Grace's and Barbara's evaluations submitted and Alan's draft; confidential content marked. */
    private Long completedInterview() throws Exception {
        Long interview = data.interviewWithQuestions(setup, "IN_PROGRESS",
                List.of(setup.grace(), setup.barbara(), alan));
        jdbcTemplate.update("update interview_question set question_text = ?, expected_answer = ?, rubric_score_3 = ? "
                + "where interview_id = ?", QUESTION_TEXT, EXPECTED_ANSWER, RUBRIC, interview);
        submit(interview, setup.grace(), "Grace", 4, 2, "YES", NOTE);
        submit(interview, setup.barbara(), "Barbara", 2, 4, "NO", null);
        Long alans = start(interview, alan);
        as(json(put("/api/v1/evaluations/" + alans), """
                {"recommendation": "STRONG_YES", "generalFeedback": "%s", "version": 0}
                """.formatted(DRAFT_TEXT)), alan).andExpect(status().isOk());
        data.setInterviewStatus(interview, "COMPLETED");
        return interview;
    }

    private void submit(Long interview, Long user, String name, int java, int design, String recommendation,
            String note) throws Exception {
        Long id = start(interview, user);
        as(json(put("/api/v1/evaluations/" + id), """
                {"recommendation": "%s", "generalFeedback": "%s's feedback.", "strengths": "%s's strengths.",
                    "weaknesses": "%s's weaknesses.",
                    "scores": [{"competencyId": %d, "evidence": "%s's evidence."}, {"competencyId": %d}],
                    "questions": [{"questionId": %d, "score": %d, "notAsked": false, "note": %s},
                        {"questionId": %d, "score": %d, "notAsked": false}],
                    "version": 0}
                """.formatted(recommendation, name, name, name, setup.java(), name, setup.design(),
                setup.javaQuestion(), java, note == null ? "null" : "\"" + note + "\"", setup.designQuestion(),
                design)), user).andExpect(status().isOk());
        as(json(post("/api/v1/evaluations/" + id + "/submit"), "{\"version\": 1}"), user)
                .andExpect(status().isOk());
    }

    private Long start(Long interview, Long user) throws Exception {
        String body = as(post("/api/v1/interviews/" + interview + "/evaluations"), user)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.parse(body).read("$.id", Long.class);
    }

    /** Replaces the interview's hiring managers through HR's API. */
    private void assign(Long interview, Long... hiringManagers) throws Exception {
        long version = JsonPath.parse(asHr(get("/api/v1/interviews/" + interview)).andReturn().getResponse()
                .getContentAsString()).read("$.version", Long.class);
        asHr(json(put("/api/v1/interviews/" + interview + "/hiring-managers"), """
                {"hiringManagerIds": %s, "version": %d}
                """.formatted(List.of(hiringManagers), version))).andExpect(status().isOk());
    }

    private static String report(Long interview) {
        return "/api/v1/interviews/" + interview + "/report";
    }

    private ResultActions asHr(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.with(csrf()).with(user(String.valueOf(hr)).roles("HR")));
    }

    private ResultActions asHiringManager(MockHttpServletRequestBuilder request, Long user) throws Exception {
        return mockMvc.perform(request.with(csrf()).with(user(String.valueOf(user)).roles("HIRING_MANAGER")));
    }

    private ResultActions as(MockHttpServletRequestBuilder request, Long user) throws Exception {
        return mockMvc.perform(request.with(csrf()).with(user(String.valueOf(user)).roles("INTERVIEWER")));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
