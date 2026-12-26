package com.lean.techgauge;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import com.lean.techgauge.common.RequestId;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.json.JsonMapper;

/**
 * AUD-14: the main hiring workflow, end to end through the REST API, as in production: the application's datasource
 * is the restricted role of AUD-09 and Liquibase ran as the owner. Every step is an HTTP request of a real user who
 * logged in through the login endpoint and carries the JWT it was given. Nothing is seeded or called directly: even
 * the first technical administrator is created at startup from the configuration, and the administrator creates the
 * other users.
 *
 * <p>It is one test method, because the steps depend on each other (the report needs the submitted evaluations, the
 * audit log needs everything before it); each step is a small method, so that a failure points at the step. The
 * restricted role cannot delete from the audit log, so the test has its own context and does not clean up.
 */
@SpringBootTest(properties = {
        "techgauge.admin.email=ada.admin@example.com",
        "techgauge.admin.password=" + WorkflowEndToEndTests.TEMPORARY_PASSWORD})
@AutoConfigureMockMvc
@Import(AppRoleTestcontainersConfiguration.class)
@DirtiesContext
class WorkflowEndToEndTests {

    static final String TEMPORARY_PASSWORD = "Temporary-password-1";
    private static final String PASSWORD = "Chosen-password-2026";

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String API = "/api/v1";

    // The content of the questions that interviewers and administrators may read, and nobody else
    private static final String JAVA_TEXT = "Explain how the JVM garbage collector decides what to collect.";
    private static final String JAVA_ANSWER = "Reachability from GC roots, generations and the collector in use.";
    private static final String DESIGN_TEXT = "Design a rate limiter for a public API.";
    private static final String DESIGN_ANSWER = "Token bucket per client, shared state, failure modes.";
    private static final String EDITED_TEXT = "EDITED after the interview was created: explain the JVM memory model.";
    private static final String EDITED_ANSWER = "EDITED expected answer: happens-before and volatile.";
    private static final String GRACE_NOTE = "Grace private note about the Java answer.";
    private static final String ALAN_NOTE = "Alan private note about the Java answer.";
    private static final String DECISION_REQUEST_ID = "workflow-decision-1";
    private static final String DECISION_REASON = "The mandatory Java competency is below its minimum.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /** A logged-in user: the ID and the access token of the login after the password change. */
    private record Account(Long id, String token) {
    }

    private Account admin;
    private Account hr;
    private Account grace;
    private Account alan;
    private Account barbara;
    private Account hana;
    private Account otto;

    private long seniorityId;
    private long javaId;
    private long designId;
    private long roleId;
    private long javaQuestionId;
    private long designQuestionId;
    private long javaQuestionVersionId;
    private long templateId;
    private long candidateId;
    private long applicationId;
    private long interviewId;
    private long graceEvaluationId;
    private long alanEvaluationId;

    @Test
    void theHiringWorkflowWorksEndToEndAsTheRestrictedRole() throws Exception {
        assertThat(jdbcTemplate.queryForObject("select current_user", String.class))
                .isEqualTo(TestcontainersConfiguration.APP_ROLE);

        step1TheAdministratorCreatesTheUsers();
        step2TheAdministratorBuildsTheCatalogue();
        step3HrCreatesTheCandidateAndTheInterview();
        step4TheInterviewKeepsItsSnapshotWhenTheQuestionBankChanges();
        step5TheInterviewersAreTheOnlyOnesWhoOpenTheWorkspace();
        step6TheInterviewersEvaluateAndDisagree();
        step7HrAndTheHiringManagerReadTheReport();
        step8TheHiringManagerRecordsTheDecision();
        step9TheAuditLogRecordedTheWorkflow();
    }

    // Step 1: users. The first administrator comes from the configuration; the others are created through the API.

    private void step1TheAdministratorCreatesTheUsers() throws Exception {
        admin = firstLogin("ada.admin@example.com");
        hr = createUser("helen.ross@example.com", "Helen", "Ross", "HR");
        grace = createUser("grace.hopper@example.com", "Grace", "Hopper", "INTERVIEWER");
        alan = createUser("alan.turing@example.com", "Alan", "Turing", "INTERVIEWER");
        barbara = createUser("barbara.liskov@example.com", "Barbara", "Liskov", "INTERVIEWER");
        hana = createUser("hana.lee@example.com", "Hana", "Lee", "HIRING_MANAGER");
        otto = createUser("otto.brandt@example.com", "Otto", "Brandt", "HIRING_MANAGER");

        // The token of the new login carries the user's role
        DocumentContext me = get(hr.token(), "/me");
        assertThat(me.<List<String>>read("$.roles")).containsExactly("HR");
        assertThat(me.<Boolean>read("$.mustChangePassword")).isFalse();
    }

    // Step 2: the catalogue, by the technical administrator only.

    private void step2TheAdministratorBuildsTheCatalogue() throws Exception {
        seniorityId = id(post(admin.token(), "/seniority-levels",
                Map.of("code", "SENIOR", "name", "Senior", "displayOrder", 3)), "$.id");
        javaId = id(post(admin.token(), "/competencies", Map.of("name", "Java and JVM", "category", "BACKEND",
                "evaluationCriteria", "Knows the JVM, the language and its libraries in depth.")), "$.id");
        designId = id(post(admin.token(), "/competencies", Map.of("name", "System Design",
                "category", "ARCHITECTURE", "evaluationCriteria", "Designs scalable and resilient systems.")), "$.id");

        // The role: Java 60 percent, mandatory with a minimum of 3; System Design 40 percent
        DocumentContext role = post(admin.token(), "/engineering-roles", Map.of("name", "Senior Software Developer",
                "seniorityLevelId", seniorityId, "defaultDurationMinutes", 60));
        roleId = id(role, "$.id");
        role = put(admin.token(), "/engineering-roles/" + roleId + "/competencies", Map.of(
                "competencies", List.of(
                        Map.of("competencyId", javaId, "weight", 60, "mandatory", true, "minimumScore", 3,
                                "expectedScore", 4),
                        Map.of("competencyId", designId, "weight", 40, "mandatory", false)),
                "version", version(role)));
        assertThat(role.<Integer>read("$.totalWeight")).isEqualTo(100);
        role = patch(admin.token(), "/engineering-roles/" + roleId + "/status",
                Map.of("active", true, "version", version(role)));
        assertThat(role.<Boolean>read("$.active")).isTrue();

        javaQuestionId = createActiveQuestion("Garbage collection", javaId, "THEORETICAL", JAVA_TEXT, JAVA_ANSWER,
                "Java rubric");
        javaQuestionVersionId = id(get(admin.token(), "/questions/" + javaQuestionId), "$.currentVersion.id");
        designQuestionId = createActiveQuestion("Rate limiter", designId, "SYSTEM_DESIGN", DESIGN_TEXT,
                DESIGN_ANSWER, "Design rubric");

        // The template copies the role's competencies; the questions are chosen, then it becomes active
        DocumentContext template = post(admin.token(), "/interview-templates", Map.of(
                "name", "Senior Developer", "engineeringRoleId", roleId, "durationMinutes", 60));
        templateId = id(template, "$.id");
        assertThat(template.<Integer>read("$.totalWeight")).isEqualTo(100);
        template = put(admin.token(), "/interview-templates/" + templateId + "/questions", Map.of(
                "questions", List.of(Map.of("questionId", javaQuestionId), Map.of("questionId", designQuestionId)),
                "version", version(template)));
        assertThat(template.<List<String>>read("$.activationIssues")).isEmpty();
        template = patch(admin.token(), "/interview-templates/" + templateId + "/status",
                Map.of("status", "ACTIVE", "version", version(template)));
        assertThat(template.<String>read("$.status")).isEqualTo("ACTIVE");

        // The bank holds expected answers and rubrics: neither HR nor an interviewer reads it
        refuseWithProblem(HttpMethod.GET, hr.token(), "/questions/" + javaQuestionId, 403,
                "You do not have permission to perform this action.");
        refuse(HttpMethod.GET, hana.token(), "/questions/" + javaQuestionId, null, 403);
        // No token at all
        refuse(HttpMethod.GET, null, "/questions/" + javaQuestionId, null, 401);
        refuse(HttpMethod.GET, grace.token(), "/questions/" + javaQuestionId, null, 403);
        refuse(HttpMethod.POST, hr.token(), "/competencies", Map.of("name", "X", "category", "BACKEND",
                "evaluationCriteria", "X"), 403);
    }

    // Step 3: HR.

    private void step3HrCreatesTheCandidateAndTheInterview() throws Exception {
        DocumentContext candidate = post(hr.token(), "/candidates",
                Map.of("fullName", "Linus Candidate", "email", "linus.candidate@example.com"));
        candidateId = id(candidate, "$.id");
        candidate = call(HttpMethod.POST, hr.token(), "/candidates/" + candidateId + "/applications",
                Map.of("engineeringRoleId", roleId, "version", version(candidate)), 200);
        applicationId = id(candidate, "$.applications[0].id");
        assertThat(candidate.<String>read("$.applications[0].status")).isEqualTo("NEW");

        // The candidate's data is HR's: an interviewer cannot list candidates
        refuse(HttpMethod.GET, grace.token(), "/candidates", null, 403);

        // The options HR chooses from: the active template of the role, only users with the INTERVIEWER role
        DocumentContext templates = get(hr.token(), "/interviews/template-options?applicationId=" + applicationId);
        assertThat(templates.<List<Integer>>read("$[*].id")).containsExactly((int) templateId);
        assertThat(get(hr.token(), "/interviews/interviewer-options").<List<Integer>>read("$[*].id"))
                .containsExactlyInAnyOrder(grace.id().intValue(), alan.id().intValue(), barbara.id().intValue());

        DocumentContext interview = post(hr.token(), "/interviews", Map.of(
                "candidateApplicationId", applicationId, "interviewTemplateId", templateId,
                "scheduledAt", Instant.now().plus(Duration.ofDays(30)).truncatedTo(ChronoUnit.SECONDS).toString(),
                "interviewerIds", List.of(grace.id(), alan.id())));
        interviewId = id(interview, "$.id");
        assertThat(interview.<String>read("$.status")).isEqualTo("DRAFT");
        assertThat(interview.<String>read("$.candidate.fullName")).isEqualTo("Linus Candidate");
        assertThat(interview.<List<Integer>>read("$.interviewers[*].id"))
                .containsExactlyInAnyOrder(grace.id().intValue(), alan.id().intValue());
        assertThat(interview.<List<String>>read("$.competencies[*].name"))
                .containsExactly("Java and JVM", "System Design");
        assertThat(interview.<List<String>>read("$.questions[*].title"))
                .containsExactly("Garbage collection", "Rate limiter");

        // The hiring manager who will read the report and decide
        interview = put(hr.token(), "/interviews/" + interviewId + "/hiring-managers",
                Map.of("hiringManagerIds", List.of(hana.id()), "version", version(interview)));
        assertThat(interview.<List<Integer>>read("$.hiringManagers[*].id")).containsExactly(hana.id().intValue());

        // HR sees the structure of the interview, never the content of its questions
        String hrView = get(hr.token(), "/interviews/" + interviewId).jsonString();
        assertThat(hrView).doesNotContain(JAVA_TEXT, JAVA_ANSWER, "Java rubric");
    }

    // Step 4: the snapshot.

    private void step4TheInterviewKeepsItsSnapshotWhenTheQuestionBankChanges() throws Exception {
        // The administrator edits the Java question: a new version, now the current one in the bank
        DocumentContext question = get(admin.token(), "/questions/" + javaQuestionId);
        question = post(admin.token(), "/questions/" + javaQuestionId + "/versions", Map.of(
                "content", content(EDITED_TEXT, EDITED_ANSWER, "Edited rubric"), "version", version(question)));
        assertThat(question.<Integer>read("$.currentVersionNumber")).isEqualTo(2);
        assertThat(question.<String>read("$.currentVersion.questionText")).isEqualTo(EDITED_TEXT);

        // The interview still points at version 1
        DocumentContext interview = get(hr.token(), "/interviews/" + interviewId);
        assertThat(interview.<Integer>read("$.questions[0].questionVersionNumber")).isEqualTo(1);
        assertThat(id(interview, "$.questions[0].questionVersionId")).isEqualTo(javaQuestionVersionId);
        assertThat(interview.<Integer>read("$.questions[1].questionVersionNumber")).isEqualTo(1);

        // Interviewers see an interview only once it is scheduled
        refuse(HttpMethod.GET, grace.token(), "/interviews/" + interviewId + "/workspace", null, 404);
        assertThat(get(grace.token(), "/interviews/assigned-to-me").<Integer>read("$.totalElements")).isZero();

        // HR schedules it and it starts; the version changes with every update
        interview = patch(hr.token(), "/interviews/" + interviewId + "/status",
                Map.of("status", "SCHEDULED", "version", version(interview)));
        assertThat(interview.<String>read("$.status")).isEqualTo("SCHEDULED");
        interview = patch(hr.token(), "/interviews/" + interviewId + "/status",
                Map.of("status", "IN_PROGRESS", "version", version(interview)));
        assertThat(interview.<String>read("$.status")).isEqualTo("IN_PROGRESS");
    }

    // Step 5: access to the workspace.

    private void step5TheInterviewersAreTheOnlyOnesWhoOpenTheWorkspace() throws Exception {
        String workspace = "/interviews/" + interviewId + "/workspace";

        // Barbara is an interviewer, but not assigned to this interview: it does not exist for her
        refuseWithProblem(HttpMethod.GET, barbara.token(), workspace, 404,
                "Interview " + interviewId + " was not found.");
        refuse(HttpMethod.POST, barbara.token(), "/interviews/" + interviewId + "/evaluations", null, 404);
        assertThat(get(barbara.token(), "/interviews/assigned-to-me").<Integer>read("$.totalElements")).isZero();

        // Role checks: HR has no workspace, an interviewer has no HR view of the interview
        refuse(HttpMethod.GET, hr.token(), workspace, null, 403);
        refuse(HttpMethod.GET, alan.token(), "/interviews/" + interviewId, null, 403);
        refuse(HttpMethod.GET, hana.token(), workspace, null, 403);

        assertThat(get(alan.token(), "/interviews/assigned-to-me").<List<Integer>>read("$.content[*].id"))
                .containsExactly((int) interviewId);
    }

    // Step 6: the evaluations.

    private void step6TheInterviewersEvaluateAndDisagree() throws Exception {
        // Grace: Java 4, System Design 5, recommends yes
        graceEvaluationId = evaluate(grace, "YES", GRACE_NOTE, 4, 5, "Solid on the JVM, strong on design.");
        // Alan: Java 1 (below the minimum of 3), System Design 5, recommends no
        alanEvaluationId = evaluate(alan, "NO", ALAN_NOTE, 1, 5, "Could not explain the collector at all.");

        // An interviewer reads only their own evaluation: the other one does not exist for them
        refuse(HttpMethod.GET, alan.token(), "/evaluations/" + graceEvaluationId, null, 404);
        refuse(HttpMethod.PUT, alan.token(), "/evaluations/" + graceEvaluationId, Map.of("version", 0), 404);
        assertThat(get(grace.token(), "/evaluations/" + graceEvaluationId).<String>read("$.status"))
                .isEqualTo("SUBMITTED");

        // The evaluation holds the question notes: only its interviewer reads it, not HR nor the hiring manager
        refuse(HttpMethod.GET, hr.token(), "/evaluations/" + graceEvaluationId, null, 403);
        refuse(HttpMethod.GET, hana.token(), "/evaluations/" + graceEvaluationId, null, 403);

        // The interview is not completed yet: no report
        refuse(HttpMethod.GET, hr.token(), "/interviews/" + interviewId + "/report", null, 409);
    }

    /** The interviewer opens the workspace, checks the snapshot, evaluates both questions and submits. */
    private long evaluate(Account interviewer, String recommendation, String note, int javaScore, int designScore,
            String feedback) throws Exception {
        DocumentContext workspace = get(interviewer.token(), "/interviews/" + interviewId + "/workspace");
        assertThat(workspace.<String>read("$.status")).isEqualTo("IN_PROGRESS");
        assertThat(workspace.<String>read("$.candidate.fullName")).isEqualTo("Linus Candidate");
        assertThat(workspace.<List<String>>read("$.questions[*].title"))
                .containsExactly("Garbage collection", "Rate limiter");
        // The snapshot: the original text, expected answer and rubric, not the edited version of the bank
        assertThat(workspace.<String>read("$.questions[0].questionText")).isEqualTo(JAVA_TEXT);
        assertThat(workspace.<String>read("$.questions[0].expectedAnswer")).isEqualTo(JAVA_ANSWER);
        assertThat(workspace.<List<String>>read("$.questions[0].rubric"))
                .containsExactly("Java rubric 1", "Java rubric 2", "Java rubric 3", "Java rubric 4", "Java rubric 5");
        assertThat(workspace.<Integer>read("$.questions[0].questionVersionNumber")).isEqualTo(1);
        assertThat(workspace.<String>read("$.questions[1].questionText")).isEqualTo(DESIGN_TEXT);
        assertThat(workspace.<String>read("$.questions[1].expectedAnswer")).isEqualTo(DESIGN_ANSWER);
        assertThat(workspace.jsonString()).doesNotContain("EDITED", "Edited rubric");

        DocumentContext started = call(HttpMethod.POST, interviewer.token(),
                "/interviews/" + interviewId + "/evaluations", null, 201);
        long evaluationId = id(started, "$.id");
        assertThat(started.<String>read("$.status")).isEqualTo("DRAFT");

        DocumentContext draft = put(interviewer.token(), "/evaluations/" + evaluationId, Map.of(
                "recommendation", recommendation,
                "generalFeedback", feedback,
                "strengths", "Communication.",
                "weaknesses", "Depth in some areas.",
                "scores", List.of(
                        Map.of("competencyId", javaId, "evidence", "Evidence for Java."),
                        Map.of("competencyId", designId, "evidence", "Evidence for design.")),
                "questions", List.of(
                        Map.of("questionId", javaQuestionId, "score", javaScore, "note", note),
                        Map.of("questionId", designQuestionId, "score", designScore)),
                "version", version(started)));
        // The backend calculated the competency scores from the question scores; the client sent none
        assertThat(draft.<List<Double>>read("$.scores[*].score")).containsExactly((double) javaScore,
                (double) designScore);

        DocumentContext submitted = call(HttpMethod.POST, interviewer.token(),
                "/evaluations/" + evaluationId + "/submit", Map.of("version", version(draft)), 200);
        assertThat(submitted.<String>read("$.status")).isEqualTo("SUBMITTED");
        // A submitted evaluation is final
        refuse(HttpMethod.PUT, interviewer.token(), "/evaluations/" + evaluationId,
                Map.of("recommendation", "STRONG_YES", "version", version(submitted)), 409);
        return evaluationId;
    }

    // Step 7: the report.

    @SuppressWarnings("unchecked")
    private void step7HrAndTheHiringManagerReadTheReport() throws Exception {
        DocumentContext completed = patch(hr.token(), "/interviews/" + interviewId + "/status", Map.of(
                "status", "COMPLETED", "version", version(get(hr.token(), "/interviews/" + interviewId))));
        assertThat(completed.<String>read("$.status")).isEqualTo("COMPLETED");

        String reportPath = "/interviews/" + interviewId + "/report";
        for (Account reader : List.of(hr, hana)) {
            DocumentContext report = get(reader.token(), reportPath);
            assertThat(report.<Integer>read("$.interviewId")).isEqualTo((int) interviewId);
            assertThat(report.<String>read("$.candidate.fullName")).isEqualTo("Linus Candidate");
            assertThat(report.<String>read("$.engineeringRole.name")).isEqualTo("Senior Software Developer");
            assertThat(report.<String>read("$.templateName")).isEqualTo("Senior Developer");
            assertThat(report.<Boolean>read("$.complete")).isTrue();
            assertThat(report.<List<String>>read("$.interviewers[*].progress"))
                    .containsExactly("SUBMITTED", "SUBMITTED");

            // The backend calculated the scores: Java (weight 60): 4 and 1; System Design (weight 40): 5 and 5
            Map<String, Object> java = one(report, "$.competencies[?(@.name=='Java and JVM')]");
            Map<String, Object> design = one(report, "$.competencies[?(@.name=='System Design')]");
            assertThat(dbl(java.get("weight"))).isEqualTo(60.0);
            assertThat(java.get("mandatory")).isEqualTo(true);
            assertThat(dbl(java.get("minimumScore"))).isEqualTo(3.0);

            // Conflicting assessments are shown one by one, with the disagreement flagged, and not only averaged
            List<Map<String, Object>> javaScores = (List<Map<String, Object>>) java.get("scores");
            assertThat(javaScores).hasSize(2);
            assertThat(scoreOf(javaScores, grace)).isEqualTo(4.0);
            assertThat(scoreOf(javaScores, alan)).isEqualTo(1.0);
            assertThat(dbl(java.get("combinedScore"))).isEqualTo(2.5);
            assertThat(java.get("interviewersDisagree")).isEqualTo(true);
            List<Map<String, Object>> designScores = (List<Map<String, Object>>) design.get("scores");
            assertThat(scoreOf(designScores, grace)).isEqualTo(5.0);
            assertThat(scoreOf(designScores, alan)).isEqualTo(5.0);
            assertThat(dbl(design.get("combinedScore"))).isEqualTo(5.0);
            assertThat(design.get("interviewersDisagree")).isEqualTo(false);

            // The mandatory threshold stands apart from the overall score: the overall score is 3.5, above
            // the minimum of 3, and the Java competency still misses its minimum, which Alan's score caused
            assertThat(dbl(report.read("$.overallScore"))).isEqualTo(3.5);
            assertThat(java.get("thresholdMet")).isEqualTo(false);
            assertThat(((List<Number>) java.get("interviewersBelowMinimum")).stream().map(Number::longValue))
                    .containsExactly(alan.id());
            assertThat(design.get("thresholdMet")).isNull();
            assertThat(report.<Boolean>read("$.mandatoryThresholdsMet")).isFalse();

            // Each interviewer's evaluation stays separate, with their own recommendation and overall score; the
            // recommendations are not merged into one
            assertThat(one(report, "$.evaluations[?(@.interviewer.id==" + grace.id() + ")]"))
                    .containsEntry("recommendation", "YES");
            assertThat(one(report, "$.evaluations[?(@.interviewer.id==" + alan.id() + ")]"))
                    .containsEntry("recommendation", "NO");
            assertThat(dbl(one(report, "$.evaluations[?(@.interviewer.id==" + grace.id() + ")]")
                    .get("overallScore"))).isEqualTo(4.4);
            assertThat(dbl(one(report, "$.evaluations[?(@.interviewer.id==" + alan.id() + ")]")
                    .get("overallScore"))).isEqualTo(2.6);
            assertThat(report.<Map<String, Object>>read("$")).doesNotContainKeys("recommendation", "overallRecommendation");
            assertThat(report.<List<String>>read("$.evaluations[*].recommendation"))
                    .containsExactlyInAnyOrder("YES", "NO");

            // The written feedback of each interviewer is what the report is for
            Map<String, Object> graceEvaluation = one(report, "$.evaluations[?(@.interviewer.id==" + grace.id() + ")]");
            assertThat(graceEvaluation).containsEntry("generalFeedback", "Solid on the JVM, strong on design.")
                    .containsEntry("strengths", "Communication.").containsEntry("weaknesses", "Depth in some areas.");
            assertThat(one(report, "$.evaluations[?(@.interviewer.id==" + alan.id() + ")]"))
                    .containsEntry("generalFeedback", "Could not explain the collector at all.");

            // No decision yet; only the hiring manager of the interview may record it
            assertThat(report.<Object>read("$.hiringDecision")).isNull();
            assertThat(report.<Boolean>read("$.canRecordDecision")).isEqualTo(reader == hana);

            // Not the content of the questions, the question notes or the contact details of the candidate
            assertThat(report.jsonString()).doesNotContain(JAVA_TEXT, JAVA_ANSWER, DESIGN_TEXT, DESIGN_ANSWER,
                    "Java rubric", GRACE_NOTE, ALAN_NOTE, "linus.candidate@example.com");
        }

        // Who may not read the report: interviewers (also those who evaluated), a hiring manager of no interview
        refuse(HttpMethod.GET, grace.token(), reportPath, null, 403);
        refuse(HttpMethod.GET, barbara.token(), reportPath, null, 403);
        refuse(HttpMethod.GET, otto.token(), reportPath, null, 404);
        refuse(HttpMethod.GET, admin.token(), reportPath, null, 403);
    }

    // Step 8: the decision.

    private void step8TheHiringManagerRecordsTheDecision() throws Exception {
        String path = "/interviews/" + interviewId + "/hiring-decision";
        Map<String, Object> decision = Map.of("decision", "NO_HIRE", "reason", DECISION_REASON);

        refuse(HttpMethod.POST, grace.token(), path, decision, 403);
        refuse(HttpMethod.POST, hr.token(), path, decision, 403);
        refuse(HttpMethod.POST, otto.token(), path, decision, 404);

        MockHttpServletResponse response = send(HttpMethod.POST, hana.token(), path, decision, DECISION_REQUEST_ID);
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(201);
        // The filter accepts a request ID such as a proxy sends and returns it
        assertThat(response.getHeader(RequestId.HEADER)).isEqualTo(DECISION_REQUEST_ID);
        DocumentContext recorded = JsonPath.parse(response.getContentAsString());
        assertThat(recorded.<String>read("$.decision")).isEqualTo("NO_HIRE");
        assertThat(recorded.<String>read("$.reason")).isEqualTo(DECISION_REASON);
        assertThat(recorded.<Integer>read("$.decidedBy.id")).isEqualTo(hana.id().intValue());

        // Once, and final
        refuse(HttpMethod.POST, hana.token(), path, Map.of("decision", "HIRE", "reason", "Changed my mind."), 409);

        // The report shows the decision with who made it, to HR and to the hiring manager
        for (Account reader : List.of(hr, hana)) {
            DocumentContext report = get(reader.token(), "/interviews/" + interviewId + "/report");
            assertThat(report.<String>read("$.hiringDecision.decision")).isEqualTo("NO_HIRE");
            assertThat(report.<String>read("$.hiringDecision.decidedBy.lastName")).isEqualTo("Lee");
            assertThat(report.<Boolean>read("$.canRecordDecision")).isFalse();
        }
        DocumentContext reports = get(hana.token(), "/reports");
        assertThat(reports.<List<Integer>>read("$.content[*].interviewId")).containsExactly((int) interviewId);
        assertThat(reports.<List<String>>read("$.content[*].hiringDecision")).containsExactly("NO_HIRE");
        assertThat(reports.<List<Integer>>read("$.content[*].submittedEvaluations")).containsExactly(2);
        refuse(HttpMethod.GET, otto.token(), "/interviews/" + interviewId + "/report", null, 404);
    }

    // Step 9: the audit log.

    @SuppressWarnings("unchecked")
    private void step9TheAuditLogRecordedTheWorkflow() throws Exception {
        // Only technical administrators read it
        refuse(HttpMethod.GET, hr.token(), "/audit-logs", null, 403);
        refuse(HttpMethod.GET, hana.token(), "/audit-logs", null, 403);

        DocumentContext page = get(admin.token(), "/audit-logs?direction=ASC&size=100");
        assertThat(page.<Integer>read("$.totalPages")).isEqualTo(1);
        List<Map<String, Object>> entries = page.read("$.content");

        // Oldest first, and the order of the IDs is the order of the time
        List<Long> ids = entries.stream().map(entry -> number(entry.get("id")).longValue()).toList();
        assertThat(ids).isSorted();
        // The application starts with the first administrator, created by the application itself
        assertThat(entries.getFirst()).containsEntry("action", "FIRST_ADMINISTRATOR_CREATED");
        assertThat(entries.getFirst().get("actor")).isNull();
        // Login is not an audited operation, and no password or text of the workflow reaches the log
        assertThat(entries).noneMatch(entry -> entry.get("action").toString().contains("LOGIN"));
        assertThat(page.jsonString()).doesNotContain(PASSWORD, TEMPORARY_PASSWORD, DECISION_REASON, GRACE_NOTE,
                ALAN_NOTE, JAVA_ANSWER, EDITED_ANSWER, "linus.candidate@example.com");

        // The business workflow, in order, with the actor and the record it is about
        Set<String> workflowEntities = Set.of("CANDIDATE", "CANDIDATE_APPLICATION", "INTERVIEW", "EVALUATION",
                "HIRING_DECISION");
        List<Map<String, Object>> workflow = entries.stream()
                .filter(entry -> workflowEntities.contains(entry.get("entityType").toString())).toList();
        assertThat(workflow.stream().map(WorkflowEndToEndTests::summary).toList()).containsExactly(
                summary("CANDIDATE_CREATED", hr, candidateId),
                summary("APPLICATION_ADDED", hr, applicationId),
                summary("INTERVIEW_CREATED", hr, interviewId),
                summary("HIRING_MANAGERS_CHANGED", hr, interviewId),
                summary("INTERVIEW_STATUS_CHANGED", hr, interviewId),
                summary("INTERVIEW_STATUS_CHANGED", hr, interviewId),
                summary("INTERVIEW_WORKSPACE_VIEWED", grace, interviewId),
                summary("EVALUATION_SUBMITTED", grace, graceEvaluationId),
                summary("INTERVIEW_WORKSPACE_VIEWED", alan, interviewId),
                summary("EVALUATION_SUBMITTED", alan, alanEvaluationId),
                summary("INTERVIEW_STATUS_CHANGED", hr, interviewId),
                summary("HIRING_DECISION_RECORDED", hana, interviewId));

        // The details are IDs, codes and changes, never the content
        Map<String, Object> created = nth(workflow, "INTERVIEW_CREATED", 0);
        assertThat(created).containsEntry("entityType", "INTERVIEW");
        Map<String, Object> createdDetails = (Map<String, Object>) created.get("details");
        assertThat(number(createdDetails.get("candidateApplicationId")).longValue()).isEqualTo(applicationId);
        assertThat(number(createdDetails.get("interviewTemplateId")).longValue()).isEqualTo(templateId);
        assertThat(((List<Number>) createdDetails.get("interviewerIds")).stream().map(Number::longValue))
                .containsExactlyInAnyOrder(grace.id(), alan.id());
        assertThat(((List<Number>) ((Map<String, Object>) nth(workflow, "HIRING_MANAGERS_CHANGED", 0).get("details")).get("added")).stream()
                .map(Number::longValue)).containsExactly(hana.id());
        assertThat((Map<String, Object>) nth(workflow, "INTERVIEW_STATUS_CHANGED", 0).get("details"))
                .containsEntry("from", "DRAFT").containsEntry("to", "SCHEDULED");
        assertThat((Map<String, Object>) nth(workflow, "INTERVIEW_STATUS_CHANGED", 1).get("details"))
                .containsEntry("from", "SCHEDULED").containsEntry("to", "IN_PROGRESS");
        assertThat((Map<String, Object>) nth(workflow, "INTERVIEW_STATUS_CHANGED", 2).get("details"))
                .containsEntry("from", "IN_PROGRESS").containsEntry("to", "COMPLETED");
        assertThat(number(((Map<String, Object>) nth(workflow, "EVALUATION_SUBMITTED", 0).get("details")).get("interviewId")).longValue())
                .isEqualTo(interviewId);
        assertThat((Map<String, Object>) nth(workflow, "HIRING_DECISION_RECORDED", 0).get("details"))
                .containsEntry("decision", "NO_HIRE");
        // Every entry of the workflow was made by a request, which has an ID; the actor is named
        assertThat(workflow).allSatisfy(entry -> assertThat(entry.get("requestId")).isNotNull());
        // The request ID the caller sent (a proxy's) is the one stored with the entry of that request
        assertThat(nth(workflow, "HIRING_DECISION_RECORDED", 0)).containsEntry("requestId", DECISION_REQUEST_ID);
        assertThat(nth(workflow, "HIRING_DECISION_RECORDED", 0).get("actor")).isEqualTo(Map.of("id", hana.id().intValue(),
                "firstName", "Hana", "lastName", "Lee"));

        // The catalogue and the users, by the administrator, in the order they were made
        List<String> byAdmin = entries.stream()
                .filter(entry -> entry.get("actor") != null && actorId(entry) == admin.id())
                .map(entry -> entry.get("action").toString()).toList();
        assertThat(byAdmin).containsSubsequence(
                "USER_PASSWORD_CHANGED", "USER_CREATED", "SENIORITY_LEVEL_CREATED", "COMPETENCY_CREATED",
                "COMPETENCY_CREATED", "ENGINEERING_ROLE_CREATED", "ROLE_COMPETENCIES_CHANGED",
                "ENGINEERING_ROLE_STATUS_CHANGED", "QUESTION_CREATED", "QUESTION_STATUS_CHANGED",
                "QUESTION_CREATED", "QUESTION_STATUS_CHANGED", "TEMPLATE_CREATED", "TEMPLATE_QUESTIONS_CHANGED",
                "TEMPLATE_STATUS_CHANGED", "QUESTION_VERSION_CREATED");
        assertThat(byAdmin.stream().filter("USER_CREATED"::equals).count()).isEqualTo(6);

        // Every user changed their own temporary password, and nothing else is theirs but what they did
        for (Account user : List.of(admin, hr, grace, alan, barbara, hana, otto)) {
            assertThat(entries.stream().filter(entry -> entry.get("actor") != null && actorId(entry) == user.id())
                    .map(entry -> entry.get("action").toString()).filter("USER_PASSWORD_CHANGED"::equals).count())
                    .as("password changes of user %d", user.id()).isEqualTo(1);
        }
        // Refused and not found requests leave no entry: Barbara, Otto and the others changed nothing
        for (Account bystander : List.of(barbara, otto)) {
            assertThat(entries.stream().filter(entry -> entry.get("actor") != null
                            && actorId(entry) == bystander.id()).map(entry -> entry.get("action").toString()))
                    .containsExactly("USER_PASSWORD_CHANGED");
        }

        // The filters give the same history of the interview
        DocumentContext ofInterview = get(admin.token(),
                "/audit-logs?direction=ASC&entityType=INTERVIEW&entityId=" + interviewId);
        assertThat(ofInterview.<List<String>>read("$.content[*].action")).containsExactly(
                "INTERVIEW_CREATED", "HIRING_MANAGERS_CHANGED", "INTERVIEW_STATUS_CHANGED",
                "INTERVIEW_STATUS_CHANGED", "INTERVIEW_WORKSPACE_VIEWED", "INTERVIEW_WORKSPACE_VIEWED",
                "INTERVIEW_STATUS_CHANGED");
    }

    // Users and login

    /** The first administrator: logs in with the temporary password from the configuration. */
    private Account firstLogin(String email) throws Exception {
        return replaceTemporaryPassword(email, TEMPORARY_PASSWORD, "/users");
    }

    private static final Map<String, String> OWN_ENDPOINTS = Map.of("HR", "/candidates",
            "INTERVIEWER", "/interviews/assigned-to-me", "HIRING_MANAGER", "/reports");

    private Account createUser(String email, String firstName, String lastName, String role) throws Exception {
        DocumentContext created = post(admin.token(), "/users", Map.of("email", email, "firstName", firstName,
                "lastName", lastName, "roles", List.of(role), "temporaryPassword", TEMPORARY_PASSWORD));
        assertThat(created.<Boolean>read("$.mustChangePassword")).isTrue();
        Account account = replaceTemporaryPassword(email, TEMPORARY_PASSWORD, OWN_ENDPOINTS.get(role));
        assertThat(account.id()).isEqualTo(id(created, "$.id"));
        return account;
    }

    /**
     * The real first login: a token without roles, which only allows the password change, then a new login with the
     * new password.
     */
    private Account replaceTemporaryPassword(String email, String temporaryPassword, String ownEndpoint)
            throws Exception {
        DocumentContext first = call(HttpMethod.POST, null, "/auth/login",
                Map.of("email", email, "password", temporaryPassword), 200);
        assertThat(first.<Boolean>read("$.user.mustChangePassword")).isTrue();
        String temporaryToken = first.read("$.accessToken");
        // The token of a temporary password carries no role: the user's own endpoints refuse it
        refuse(HttpMethod.GET, temporaryToken, ownEndpoint, null, 403);
        call(HttpMethod.PUT, temporaryToken, "/me/password",
                Map.of("currentPassword", temporaryPassword, "newPassword", PASSWORD), 200);

        // The old password no longer works; the new one does
        refuse(HttpMethod.POST, null, "/auth/login", Map.of("email", email, "password", temporaryPassword), 401);
        DocumentContext logged = login(email, PASSWORD);
        assertThat(logged.<Boolean>read("$.user.mustChangePassword")).isFalse();
        return new Account(id(logged, "$.user.id"), logged.read("$.accessToken"));
    }

    private DocumentContext login(String email, String password) throws Exception {
        return call(HttpMethod.POST, null, "/auth/login", Map.of("email", email, "password", password), 200);
    }

    // Catalogue

    private long createActiveQuestion(String title, long competencyId, String type, String text, String answer,
            String rubric) throws Exception {
        DocumentContext question = post(admin.token(), "/questions", Map.of(
                "title", title, "competencyId", competencyId, "type", type, "difficulty", "ADVANCED",
                "estimatedDurationMinutes", 20, "seniorityLevelIds", List.of(seniorityId),
                "content", content(text, answer, rubric)));
        long questionId = id(question, "$.id");
        assertThat(question.<String>read("$.status")).isEqualTo("DRAFT");
        question = patch(admin.token(), "/questions/" + questionId + "/status",
                Map.of("status", "ACTIVE", "version", version(question)));
        assertThat(question.<String>read("$.status")).isEqualTo("ACTIVE");
        return questionId;
    }

    private static Map<String, Object> content(String text, String answer, String rubric) {
        return Map.of("questionText", text, "expectedAnswer", answer, "rubric", Map.of(
                "score1", rubric + " 1", "score2", rubric + " 2", "score3", rubric + " 3",
                "score4", rubric + " 4", "score5", rubric + " 5"));
    }

    // HTTP

    private DocumentContext get(String token, String path) throws Exception {
        return call(HttpMethod.GET, token, path, null, 200);
    }

    private DocumentContext post(String token, String path, Object body) throws Exception {
        return call(HttpMethod.POST, token, path, body, 201);
    }

    private DocumentContext put(String token, String path, Object body) throws Exception {
        return call(HttpMethod.PUT, token, path, body, 200);
    }

    private DocumentContext patch(String token, String path, Object body) throws Exception {
        return call(HttpMethod.PATCH, token, path, body, 200);
    }

    /** A request that must succeed with the given status; returns the JSON of the response. */
    private DocumentContext call(HttpMethod method, String token, String path, Object body, int expected)
            throws Exception {
        MockHttpServletResponse response = send(method, token, path, body);
        String content = response.getContentAsString();
        assertThat(response.getStatus()).as("%s %s answered %s", method, path, content).isEqualTo(expected);
        return JsonPath.parse(content);
    }

    /** A request that must be refused with the given status. */
    private void refuse(HttpMethod method, String token, String path, Object body, int expected) throws Exception {
        MockHttpServletResponse response = send(method, token, path, body);
        assertThat(response.getStatus())
                .as("%s %s answered %s", method, path, response.getContentAsString()).isEqualTo(expected);
    }

    /** A refusal as RFC 9457 Problem Details: application/problem+json with the status and the detail. */
    private void refuseWithProblem(HttpMethod method, String token, String path, int expected, String detail)
            throws Exception {
        MockHttpServletResponse response = send(method, token, path, null);
        assertThat(response.getStatus()).as("%s %s answered %s", method, path, response.getContentAsString())
                .isEqualTo(expected);
        assertThat(MediaType.parseMediaType(response.getContentType()).isCompatibleWith(
                MediaType.APPLICATION_PROBLEM_JSON)).as("content type %s", response.getContentType()).isTrue();
        DocumentContext problem = JsonPath.parse(response.getContentAsString());
        assertThat(problem.<Integer>read("$.status")).isEqualTo(expected);
        assertThat(problem.<String>read("$.detail")).isEqualTo(detail);
    }

    private MockHttpServletResponse send(HttpMethod method, String token, String path, Object body)
            throws Exception {
        return send(method, token, path, body, null);
    }

    private MockHttpServletResponse send(HttpMethod method, String token, String path, Object body,
            String requestId) throws Exception {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.request(method, API + path);
        if (requestId != null) {
            request.header(RequestId.HEADER, requestId);
        }
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsString(body));
        }
        return mockMvc.perform(request).andReturn().getResponse();
    }

    // Reading responses

    private static long id(DocumentContext json, String path) {
        return number(json.read(path)).longValue();
    }

    private static long version(DocumentContext json) {
        return id(json, "$.version");
    }

    private static Number number(Object value) {
        return (Number) value;
    }

    private static double dbl(Object value) {
        return number(value).doubleValue();
    }

    /** The only element a filter such as {@code $.items[?(@.name=='x')]} found. */
    private static Map<String, Object> one(DocumentContext json, String filter) {
        List<Map<String, Object>> found = json.read(filter);
        assertThat(found).as(filter).hasSize(1);
        return found.getFirst();
    }

    private static double scoreOf(List<Map<String, Object>> scores, Account interviewer) {
        return scores.stream().filter(score -> number(score.get("interviewerId")).longValue() == interviewer.id())
                .map(score -> number(score.get("score")).doubleValue()).findFirst().orElseThrow();
    }

    /** The n-th (from 0) entry of an action, so that an unexpected extra entry fails with a clear message. */
    private static Map<String, Object> nth(List<Map<String, Object>> entries, String action, int n) {
        List<Map<String, Object>> found = entries.stream().filter(entry -> action.equals(entry.get("action"))).toList();
        assertThat(found).as("audit entries of %s", action).hasSizeGreaterThan(n);
        return found.get(n);
    }

    private static long actorId(Map<String, Object> entry) {
        return number(((Map<?, ?>) entry.get("actor")).get("id")).longValue();
    }

    /** An audit entry as "ACTION by actor about record", for comparing the sequence of the workflow. */
    private static String summary(Map<String, Object> entry) {
        Object actor = entry.get("actor");
        return summary(entry.get("action").toString(), actor == null ? null : actorId(entry),
                number(entry.get("entityId")).longValue());
    }

    private static String summary(String action, Account actor, long entityId) {
        return summary(action, actor.id(), entityId);
    }

    private static String summary(String action, Long actorId, long entityId) {
        return "%s by user %s about %d".formatted(action, actorId, entityId);
    }
}
