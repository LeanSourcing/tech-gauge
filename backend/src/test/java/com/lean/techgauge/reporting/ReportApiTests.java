package com.lean.techgauge.reporting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
import com.lean.techgauge.audit.AuditEntries;
import com.lean.techgauge.evaluation.EvaluationResultsLookup;
import com.lean.techgauge.evaluation.EvaluationResultsResponse;
import com.lean.techgauge.evaluation.EvaluationTestData;
import com.lean.techgauge.evaluation.QuestionAssessmentResponse;
import com.lean.techgauge.evaluation.SubmittedEvaluationResponse;
import com.lean.techgauge.interview.InterviewLookup;
import jakarta.persistence.EntityManagerFactory;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.List;
import java.util.Map;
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
import javax.sql.DataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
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

    @Autowired
    private InterviewLookup interviewLookup;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private HiringDecisionService decisionService;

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
        // The same, except that Hana may record the decision and HR may not
        asHiringManager(get(report(interview)), hana)
                .andExpect(status().isOk())
                .andExpect(content().json(asHr.replace("\"canRecordDecision\":false", "\"canRecordDecision\":true"),
                        true));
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
            Long interview = data.interview(setup, "COMPLETED", List.of(setup.grace(), setup.barbara()));
            assign(interview, hana);
            jdbcTemplate.update("insert into hiring_decision (interview_id, decision, reason, decided_by) "
                    + "values (?, 'HIRE', 'Decided.', ?)", interview, hana);
        }

        assertThat(statementsFor(get("/api/v1/reports"))).isEqualTo(withOne);
    }

    // The final hiring decision (Step 46, RPT H1-H10)

    @Test
    void anAssignedHiringManagerRecordsTheDecisionAndEveryoneReadsIt() throws Exception {
        Long interview = completedInterview();
        assign(interview, hana);
        asHiringManager(get(report(interview)), hana)
                .andExpect(jsonPath("$.hiringDecision").value(nullValue()))
                .andExpect(jsonPath("$.canRecordDecision").value(true));
        // HR reads the report but does not decide
        asHr(get(report(interview))).andExpect(jsonPath("$.canRecordDecision").value(false));
        String applicationStatus = applicationStatusOf(interview);

        String recorded = decide(interview, hana, "HIRE", "  Strong design skills;\\n\\tJava solid.  ")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.decision").value("HIRE"))
                .andExpect(jsonPath("$.reason").value("Strong design skills;\n\tJava solid."))
                .andExpect(jsonPath("$.decidedBy.id").value(hana))
                .andExpect(jsonPath("$.decidedBy.firstName").value("Hana"))
                .andExpect(jsonPath("$.decidedBy.lastName").value("Lee"))
                .andExpect(jsonPath("$.decidedAt").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        // The time as stored, in the response and in later reads
        Instant decidedAt = jdbcTemplate.queryForObject("select decided_at from hiring_decision where interview_id = ?",
                Timestamp.class, interview).toInstant();
        assertThat(Instant.parse(JsonPath.parse(recorded).read("$.decidedAt", String.class))).isEqualTo(decidedAt);
        String asHana = asHiringManager(get(report(interview)), hana)
                .andExpect(jsonPath("$.hiringDecision.decision").value("HIRE"))
                .andExpect(jsonPath("$.hiringDecision.reason").value("Strong design skills;\n\tJava solid."))
                .andExpect(jsonPath("$.hiringDecision.decidedBy.lastName").value("Lee"))
                .andExpect(jsonPath("$.canRecordDecision").value(false))
                .andReturn().getResponse().getContentAsString();
        assertThat(Instant.parse(JsonPath.parse(asHana).read("$.hiringDecision.decidedAt", String.class)))
                .isEqualTo(decidedAt);
        asHr(get(report(interview)))
                .andExpect(jsonPath("$.canRecordDecision").value(false))
                .andExpect(content().json(asHana, true));
        asHiringManager(get("/api/v1/reports"), hana)
                .andExpect(jsonPath("$.content[0].hiringDecision").value("HIRE"));
        // The application's status stays HR's to change (H5)
        assertThat(applicationStatusOf(interview)).isEqualTo(applicationStatus).isNotIn("HIRED", "REJECTED");
        // Audited by the hiring manager, with the decision but not the reason (AUD A4, A6)
        List<AuditEntries.Entry> decisions = new AuditEntries(jdbcTemplate).all().stream()
                .filter(audited -> audited.entityType().equals("HIRING_DECISION")).toList();
        assertThat(decisions).hasSize(1);
        AuditEntries.Entry entry = decisions.getFirst();
        assertThat(entry.actorUserId()).isEqualTo(hana);
        assertThat(entry.action()).isEqualTo("HIRING_DECISION_RECORDED");
        assertThat(entry.entityType()).isEqualTo("HIRING_DECISION");
        assertThat(entry.entityId()).isEqualTo(interview);
        assertThat(entry.details()).isEqualTo(Map.of("decision", "HIRE"));
        assertThat(entry.rawDetails()).doesNotContain("Strong", "Java");
    }

    @Test
    void theListSaysWhichReportsAreDecided() throws Exception {
        Long decided = completedInterview();
        Long open = data.interview(setup, "COMPLETED", List.of(setup.grace()));
        assign(decided, hana);
        assign(open, hana);
        decide(decided, hana, "NO_HIRE", "Below the minimum in design.").andExpect(status().isCreated());

        asHiringManager(get("/api/v1/reports?direction=ASC"), hana)
                .andExpect(jsonPath("$.content[*].interviewId").value(contains(decided.intValue(), open.intValue())))
                .andExpect(jsonPath("$.content[0].hiringDecision").value("NO_HIRE"))
                .andExpect(jsonPath("$.content[1].hiringDecision").value(nullValue()));
    }

    @Test
    void theDecisionIsFinal() throws Exception {
        Long interview = completedInterview();
        assign(interview, hana, otto);
        decide(interview, hana, "HIRE", "Convincing.").andExpect(status().isCreated());

        for (Long hiringManager : List.of(hana, otto)) {
            decide(interview, hiringManager, "NO_HIRE", "Changed my mind.")
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail").value(
                            "A hiring decision has already been recorded for this interview."));
            asHiringManager(get(report(interview)), hiringManager)
                    .andExpect(jsonPath("$.canRecordDecision").value(false));
        }
        assertThat(jdbcTemplate.queryForList("select decision || ':' || reason || ':' || decided_by "
                + "from hiring_decision where interview_id = ?", String.class, interview))
                .containsExactly("HIRE:Convincing.:" + hana);
    }

    @Test
    void onlyAnAssignedHiringManagerDecides() throws Exception {
        Long interview = completedInterview();
        assign(interview, hana);

        decide(interview, otto, "HIRE", "Not mine to decide.").andExpect(status().isNotFound());
        decide(999_999L, hana, "HIRE", "Unknown.").andExpect(status().isNotFound());
        mockMvc.perform(decision(interview, "HIRE", "HR decides?").with(user(String.valueOf(hr)).roles("HR")))
                .andExpect(status().isForbidden());
        mockMvc.perform(decision(interview, "HIRE", "Interviewer.").with(user(String.valueOf(setup.grace()))
                .roles("INTERVIEWER"))).andExpect(status().isForbidden());
        mockMvc.perform(decision(interview, "HIRE", "Admin.").with(user("9999").roles("TECHNICAL_ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(decision(interview, "HIRE", "Nobody.")).andExpect(status().isUnauthorized());
        // HR who is also a hiring manager decides only when assigned (H2)
        Long both = data.user("Bea", "Hart", "HR", "HIRING_MANAGER");
        mockMvc.perform(get(report(interview)).with(user(String.valueOf(both)).roles("HR", "HIRING_MANAGER")))
                .andExpect(jsonPath("$.canRecordDecision").value(false));
        mockMvc.perform(decision(interview, "HIRE", "Not assigned.").with(user(String.valueOf(both))
                .roles("HR", "HIRING_MANAGER"))).andExpect(status().isNotFound());
        // Removed from the interview: no longer
        assign(interview);
        decide(interview, hana, "HIRE", "Removed.").andExpect(status().isNotFound());
        assign(interview, both);
        mockMvc.perform(get(report(interview)).with(user(String.valueOf(both)).roles("HR", "HIRING_MANAGER")))
                .andExpect(jsonPath("$.canRecordDecision").value(true));
        mockMvc.perform(decision(interview, "HIRE", "Assigned now.").with(user(String.valueOf(both))
                .roles("HR", "HIRING_MANAGER"))).andExpect(status().isCreated());
        assertThat(jdbcTemplate.queryForList("select decided_by from hiring_decision", Long.class))
                .containsExactly(both);
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRAFT", "SCHEDULED", "IN_PROGRESS", "CANCELLED"})
    void onlyACompletedInterviewTakesADecision(String status) throws Exception {
        Long interview = data.interview(setup, status, List.of(setup.grace()));
        jdbcTemplate.update("insert into interview_hiring_manager (interview_id, user_id) values (?, ?)", interview,
                hana);

        decide(interview, hana, "HIRE", "Too early.")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "A hiring decision can be recorded once the interview is completed."));
        assertThat(jdbcTemplate.queryForObject("select count(*) from hiring_decision", Integer.class)).isZero();
    }

    @Test
    void aProvisionalReportCanBeDecided() throws Exception {
        // No interviewer submitted (H3): the report says it is provisional, the hiring manager decides knowing it
        Long interview = data.interviewWithQuestions(setup, "COMPLETED", List.of(setup.grace()));
        assign(interview, hana);

        decide(interview, hana, "NO_HIRE", "Not enough evidence.").andExpect(status().isCreated());
        asHiringManager(get(report(interview)), hana)
                .andExpect(jsonPath("$.complete").value(false))
                .andExpect(jsonPath("$.hiringDecision.decision").value("NO_HIRE"));
    }

    @Test
    void refusesAnIncompleteOrInvalidDecision() throws Exception {
        Long interview = completedInterview();
        assign(interview, hana);

        asHiringManager(json(post(decisionPath(interview)), "{\"reason\": \"No decision.\"}"), hana)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("decision")));
        asHiringManager(json(post(decisionPath(interview)), "{\"decision\": \"MAYBE\", \"reason\": \"Unsure.\"}"),
                hana).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("decision"));
        asHiringManager(json(post(decisionPath(interview)), "{\"decision\": \"HIRE\"}"), hana)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("reason")));
        for (String reason : List.of(" \\n\\t ", "x".repeat(4001), "a\\u0000b")) {
            decide(interview, hana, "HIRE", reason)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[*].field").value(contains("reason")));
        }
        assertThat(jdbcTemplate.queryForObject("select count(*) from hiring_decision", Integer.class)).isZero();
        decide(interview, hana, "HIRE", "x".repeat(4000)).andExpect(status().isCreated());
    }

    @Test
    void theDecisionStaysWithItsHiringManagerRemovedOrDeactivated() throws Exception {
        Long interview = completedInterview();
        assign(interview, hana);
        decide(interview, hana, "HIRE", "Convincing.").andExpect(status().isCreated());

        assign(interview, otto);
        jdbcTemplate.update("update app_user set active = false where id = ?", hana);

        asHr(get(report(interview)))
                .andExpect(jsonPath("$.hiringDecision.decision").value("HIRE"))
                .andExpect(jsonPath("$.hiringDecision.decidedBy.lastName").value("Lee"));
        asHiringManager(get(report(interview)), otto)
                .andExpect(jsonPath("$.hiringDecision.decidedBy.firstName").value("Hana"))
                .andExpect(jsonPath("$.canRecordDecision").value(false));
        asHiringManager(get("/api/v1/reports"), otto)
                .andExpect(jsonPath("$.content[0].hiringDecision").value("HIRE"));
    }

    @Test
    void aSecondHiringManagerDecidingAtTheSameTimeWaitsAndIsRefused() throws Exception {
        Long interview = completedInterview();
        assign(interview, hana, otto);
        CountDownLatch recorded = new CountDownLatch(1);
        CountDownLatch commit = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            // Hana's decision is saved but not yet committed
            Future<?> hanas = executor.submit(() -> transactionTemplate.executeWithoutResult(transaction -> {
                decisionService.record(interview, hana, new RecordHiringDecisionRequest(HiringDecisionChoice.HIRE,
                        "Convincing."));
                recorded.countDown();
                await(commit);
            }));
            assertThat(recorded.await(10, TimeUnit.SECONDS)).isTrue();
            Future<MvcResult> ottos = executor.submit(() -> decide(interview, otto, "NO_HIRE", "Not convinced.")
                    .andReturn());

            // Otto waits for the interview's lock instead of seeing no decision yet
            assertThatThrownBy(() -> ottos.get(500, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
            commit.countDown();
            hanas.get(10, TimeUnit.SECONDS);
            MvcResult refused = ottos.get(10, TimeUnit.SECONDS);

            // Refused by the check after the lock, not by the primary key
            assertThat(refused.getResponse().getStatus()).isEqualTo(409);
            assertThat(JsonPath.parse(refused.getResponse().getContentAsString()).read("$.detail", String.class))
                    .isEqualTo("A hiring decision has already been recorded for this interview.");
        } finally {
            commit.countDown();
            executor.shutdownNow();
        }
        assertThat(jdbcTemplate.queryForList("select decision || ':' || decided_by from hiring_decision",
                String.class)).containsExactly("HIRE:" + hana);
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    @Test
    void aDecidingHiringManagerLocksTheInterviewForUpdate() throws Exception {
        Long interview = completedInterview();
        assign(interview, hana);

        transactionTemplate.executeWithoutResult(transaction -> {
            assertThat(interviewLookup.lockForHiringManager(interview, hana)).isPresent();
            // Another connection cannot even share the row: a second decision or a change of the interview waits
            assertThatThrownBy(() -> selectForShareNoWait(interview))
                    .isInstanceOf(SQLException.class)
                    .hasMessageContaining("could not obtain lock");
        });
        // Not a hiring manager of the interview: nothing found, nothing locked
        transactionTemplate.executeWithoutResult(transaction -> {
            assertThat(interviewLookup.lockForHiringManager(interview, otto)).isEmpty();
            assertThat(interviewLookup.lockForHiringManager(interview, setup.grace())).isEmpty();
        });
    }

    @Test
    void readsAReportWithItsDecisionWithAsManyQueriesForMoreEvaluations() throws Exception {
        Long interview = completedInterview();
        assign(interview, hana);
        long undecided = statementsFor(get(report(interview)));
        decide(interview, hana, "HIRE", "Convincing.").andExpect(status().isCreated());

        // The decision was looked for already; its hiring manager's name is one more
        assertThat(statementsFor(get(report(interview)))).isEqualTo(undecided + 1);
    }

    private String applicationStatusOf(Long interview) {
        return jdbcTemplate.queryForObject("select a.status from candidate_application a join interview i "
                + "on i.candidate_application_id = a.id where i.id = ?", String.class, interview);
    }

    private void selectForShareNoWait(Long interview) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "select id from interview where id = ? for share nowait")) {
            statement.setLong(1, interview);
            statement.executeQuery().close();
        }
    }

    private ResultActions decide(Long interview, Long hiringManager, String choice, String reason) throws Exception {
        return mockMvc.perform(decision(interview, choice, reason).with(user(String.valueOf(hiringManager))
                .roles("HIRING_MANAGER")));
    }

    /** The request; the reason is put in JSON as written, so that it may hold escapes. */
    private static MockHttpServletRequestBuilder decision(Long interview, String choice, String reason) {
        return json(post(decisionPath(interview)), """
                {"decision": "%s", "reason": "%s"}
                """.formatted(choice, reason)).with(csrf());
    }

    private static String decisionPath(Long interview) {
        return "/api/v1/interviews/" + interview + "/hiring-decision";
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
