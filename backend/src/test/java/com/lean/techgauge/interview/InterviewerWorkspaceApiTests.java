package com.lean.techgauge.interview;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lean.techgauge.TestcontainersConfiguration;
import com.lean.techgauge.audit.AuditEntries;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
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
class InterviewerWorkspaceApiTests {

    private static final String PATH = "/api/v1/interviews";
    private static final String ASSIGNED = PATH + "/assigned-to-me";
    private static final String SOONER = "2030-01-15T09:00:00Z";
    private static final String LATER = "2030-02-01T08:30:00Z";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private InterviewTestData data;
    private InterviewTestData.Setup setup;
    private Long grace;
    private Long alan;
    private Long barbara;
    private Long hr;

    @BeforeEach
    void setUp() {
        data = new InterviewTestData(jdbcTemplate);
        setup = data.standard();
        grace = setup.interviewer();
        alan = data.user("Alan", "Turing", true, "INTERVIEWER", "HR");
        barbara = data.user("Barbara", "Liskov", true, "INTERVIEWER");
        hr = data.user("Linus", "Hr", true, "HR");
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    // Authentication and authorization

    static Stream<String> paths() {
        return Stream.of(ASSIGNED, PATH + "/1/workspace");
    }

    @ParameterizedTest
    @MethodSource("paths")
    void rejectsUnauthenticatedRequests(String path) throws Exception {
        mockMvc.perform(get(path))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @ParameterizedTest
    @MethodSource("paths")
    void rejectsUsersWithoutTheInterviewerRole(String path) throws Exception {
        Long id = scheduled(List.of(grace), SOONER);
        String actualPath = path.replace("/1/", "/" + id + "/");
        for (String role : List.of("HR", "TECHNICAL_ADMIN", "HIRING_MANAGER")) {
            mockMvc.perform(get(actualPath).with(user(String.valueOf(grace)).roles(role)))
                    .andExpect(status().isForbidden())
                    .andExpect(content().string(not(containsString("Ada Lovelace"))));
        }
        mockMvc.perform(get(actualPath).with(user(String.valueOf(grace)).authorities(List.of())))
                .andExpect(status().isForbidden());
    }

    // Audit of the reads (AUD-02, B7)

    @Test
    void recordsEachOpeningByTheInterviewerWithoutTheContent() throws Exception {
        Long id = scheduled(List.of(grace), SOONER);
        Long draft = create(List.of(grace), LATER);
        AuditEntries entries = new AuditEntries(jdbcTemplate);
        int before = entries.all().size();

        mockMvc.perform(get(PATH + "/" + id + "/workspace").with(user(String.valueOf(grace)).roles("INTERVIEWER")))
                .andExpect(status().isOk());
        mockMvc.perform(get(PATH + "/" + id + "/workspace").with(user(String.valueOf(grace)).roles("INTERVIEWER")))
                .andExpect(status().isOk());
        // Not recorded: the list, an interview of others, a draft, and refusals
        mockMvc.perform(get(ASSIGNED).with(user(String.valueOf(grace)).roles("INTERVIEWER")))
                .andExpect(status().isOk());
        mockMvc.perform(get(PATH + "/" + id + "/workspace").with(user(String.valueOf(barbara)).roles("INTERVIEWER")))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(PATH + "/" + draft + "/workspace").with(user(String.valueOf(grace)).roles("INTERVIEWER")))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(PATH + "/" + id + "/workspace").with(user(String.valueOf(hr)).roles("HR")))
                .andExpect(status().isForbidden());

        List<AuditEntries.Entry> reads = entries.all().subList(before, entries.all().size());
        assertThat(reads).hasSize(2).allSatisfy(entry -> {
            assertThat(entry.actorUserId()).isEqualTo(grace);
            assertThat(entry.action()).isEqualTo("INTERVIEW_WORKSPACE_VIEWED");
            assertThat(entry.entityType()).isEqualTo("INTERVIEW");
            assertThat(entry.entityId()).isEqualTo(id);
            assertThat(entry.rawDetails()).isNull();
        });
    }

    @Test
    void showsNoWorkspaceWithoutItsAuditEntry() throws Exception {
        Long id = scheduled(List.of(grace), SOONER);

        AuditEntries.refuseAction(jdbcTemplate, "INTERVIEW_WORKSPACE_VIEWED", () -> mockMvc.perform(
                        get(PATH + "/" + id + "/workspace").with(user(String.valueOf(grace)).roles("INTERVIEWER")))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("expectedAnswer")))));
    }

    @Test
    void refusesACallerWhoIsNotIdentifiedByAUserId() throws Exception {
        scheduled(List.of(grace), SOONER);
        mockMvc.perform(get(ASSIGNED).with(user("interviewer").roles("INTERVIEWER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void keepsTheHrEndpointsClosedToInterviewers() throws Exception {
        Long id = scheduled(List.of(grace), SOONER);
        mockMvc.perform(get(PATH + "/" + id).with(as(grace))).andExpect(status().isForbidden());
        mockMvc.perform(get(PATH).with(as(grace))).andExpect(status().isForbidden());
    }

    // Workspace

    @Test
    void showsTheAssignedInterviewerTheFullCopiedContent() throws Exception {
        Long id = scheduled(List.of(grace, barbara), SOONER);

        workspace(id, grace)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.candidate.id").value(setup.candidate()))
                .andExpect(jsonPath("$.candidate.fullName").value("Ada Lovelace"))
                .andExpect(jsonPath("$.engineeringRole.name").value("Senior Software Developer"))
                .andExpect(jsonPath("$.templateName").value("Senior Developer"))
                .andExpect(jsonPath("$.templateVersion").value(3))
                .andExpect(jsonPath("$.scheduledAt").value(SOONER))
                .andExpect(jsonPath("$.durationMinutes").value(60))
                .andExpect(jsonPath("$.status").value("SCHEDULED"))
                .andExpect(jsonPath("$.interviewers[*].lastName").value(contains("Hopper", "Liskov")))
                .andExpect(jsonPath("$.competencies[*].name").value(contains("Java and JVM", "System Design")))
                .andExpect(jsonPath("$.competencies[0].weight").value(60))
                .andExpect(jsonPath("$.competencies[0].mandatory").value(true))
                .andExpect(jsonPath("$.competencies[0].minimumScore").value(3))
                .andExpect(jsonPath("$.questions[*].title")
                        .value(contains("JVM memory model", "Design a rate limiter")))
                .andExpect(jsonPath("$.questions[0].questionVersionId")
                        .value(data.versionId(setup.jvmQuestion(), 1)))
                .andExpect(jsonPath("$.questions[0].competencyId").value(setup.java()))
                .andExpect(jsonPath("$.questions[0].questionText").value("Explain the JVM memory model."))
                .andExpect(jsonPath("$.questions[0].expectedAnswer")
                        .value("Answer of Explain the JVM memory model."))
                .andExpect(jsonPath("$.questions[0].rubric").value(contains("One", "Two", "Three", "Four", "Five")))
                .andExpect(jsonPath("$.questions[0].practicalScenario").value("Scenario"))
                .andExpect(jsonPath("$.questions[0].followUpQuestions").value(contains("A follow-up")))
                .andExpect(jsonPath("$.questions[0].allocatedDurationMinutes").doesNotExist())
                .andExpect(jsonPath("$.questions[1].followUpQuestions").value(empty()))
                .andExpect(jsonPath("$.questions[1].allocatedDurationMinutes").value(25));
    }

    @Test
    void showsNoPersonalDataBeyondNames() throws Exception {
        Long id = scheduled(List.of(grace, barbara), SOONER);
        jdbcTemplate.update("update candidate set phone = '+45 20 12 34 56', internal_notes = 'Private note' "
                + "where id = ?", setup.candidate());

        String body = workspace(id, grace).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String list = mockMvc.perform(get(ASSIGNED).with(as(grace))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        for (String response : List.of(body, list)) {
            assertThat(response)
                    .doesNotContain("ada@example.com", "+45 20", "Private note", "@example.com", "email",
                            "candidateApplicationId", "available");
        }
    }

    @Test
    void keepsTheCopyWhenTheQuestionBankAndTemplateChange() throws Exception {
        Long id = scheduled(List.of(grace), SOONER);
        data.newVersion(setup.jvmQuestion(), "A newer text.");
        data.retitleQuestion(setup.jvmQuestion(), "Renamed question");
        data.renameCompetency(setup.java(), "Renamed competency");
        data.changeTemplate(setup.template(), "Renamed template", "ARCHIVED");

        workspace(id, grace)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.templateName").value("Senior Developer"))
                .andExpect(jsonPath("$.competencies[0].name").value("Java and JVM"))
                .andExpect(jsonPath("$.questions[0].title").value("JVM memory model"))
                .andExpect(jsonPath("$.questions[0].questionVersionNumber").value(1))
                .andExpect(jsonPath("$.questions[0].questionText").value("Explain the JVM memory model."));
    }

    @Test
    void hidesInterviewsTheCallerIsNotAssignedTo() throws Exception {
        Long id = scheduled(List.of(barbara), SOONER);

        workspace(id, grace)
                .andExpect(status().isNotFound())
                .andExpect(content().string(not(containsString("Ada Lovelace"))))
                .andExpect(content().string(not(containsString("JVM"))));
        workspace(Long.MAX_VALUE - 1, grace).andExpect(status().isNotFound());
    }

    @Test
    void answersAnUnassignedInterviewExactlyLikeAnUnknownOne() throws Exception {
        Long id = scheduled(List.of(barbara), SOONER);
        Long unknown = Long.MAX_VALUE - 1;

        String unassigned = workspace(id, grace).andExpect(status().isNotFound())
                .andReturn().getResponse().getContentAsString();
        String missing = workspace(unknown, grace).andExpect(status().isNotFound())
                .andReturn().getResponse().getContentAsString();

        assertThat(unassigned.replace(String.valueOf(id), "ID"))
                .isEqualTo(missing.replace(String.valueOf(unknown), "ID"));
    }

    @Test
    void reportsMalformedIds() throws Exception {
        for (String id : List.of("not-a-number", "99999999999999999999")) {
            mockMvc.perform(get(PATH + "/" + id + "/workspace").with(as(grace)))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.errors[*].field").value(contains("id")));
        }
    }

    @Test
    void namesInterviewersWhoAreNoLongerAvailable() throws Exception {
        Long id = scheduled(List.of(grace, barbara, alan), SOONER);
        data.setUserActive(barbara, false);
        jdbcTemplate.update("delete from app_user_role where user_id = ? and role = 'INTERVIEWER'", alan);

        workspace(id, grace)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.interviewers[*].lastName").value(contains("Hopper", "Liskov", "Turing")))
                .andExpect(jsonPath("$.interviewers[0].available").doesNotExist());
        mockMvc.perform(get(ASSIGNED).with(as(grace)))
                .andExpect(jsonPath("$.content[0].interviewers[*].lastName")
                        .value(contains("Hopper", "Liskov", "Turing")));
    }

    @Test
    void endsAccessWhenTheInterviewerIsRemoved() throws Exception {
        Long id = scheduled(List.of(grace, barbara), SOONER);
        workspace(id, grace).andExpect(status().isOk());

        hr(json(put(PATH + "/" + id + "/interviewers"), "{\"interviewerIds\": [%d], \"version\": 2}"
                .formatted(barbara))).andExpect(status().isOk());

        workspace(id, grace).andExpect(status().isNotFound());
        expectAssigned(get(ASSIGNED), grace);
        workspace(id, barbara).andExpect(status().isOk());
    }

    @Test
    void hidesDraftsAndCancelledInterviews() throws Exception {
        Long draft = create(List.of(grace), SOONER);
        Long cancelled = scheduled(List.of(grace), LATER);
        changeStatus(cancelled, "CANCELLED", 2);

        workspace(draft, grace).andExpect(status().isNotFound());
        workspace(cancelled, grace).andExpect(status().isNotFound());
        expectAssigned(get(ASSIGNED), grace);
    }

    @Test
    void showsInterviewsInProgressAndCompleted() throws Exception {
        Long inProgress = scheduled(List.of(grace), SOONER);
        changeStatus(inProgress, "IN_PROGRESS", 2);
        Long completed = scheduled(List.of(grace), LATER);
        changeStatus(completed, "IN_PROGRESS", 2);
        changeStatus(completed, "COMPLETED", 3);

        workspace(inProgress, grace).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
        workspace(completed, grace).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    @Test
    void givesAnHrUserWhoIsAlsoAnInterviewerOnlyTheirAssignedInterviews() throws Exception {
        Long assigned = scheduled(List.of(alan), SOONER);
        Long other = scheduled(List.of(grace), LATER);
        MockHttpServletRequestBuilder request = get(PATH + "/" + assigned + "/workspace")
                .with(user(String.valueOf(alan)).roles("HR", "INTERVIEWER"));

        mockMvc.perform(request).andExpect(status().isOk());
        mockMvc.perform(get(PATH + "/" + other + "/workspace")
                        .with(user(String.valueOf(alan)).roles("HR", "INTERVIEWER")))
                .andExpect(status().isNotFound());
    }

    // Assigned interviews

    @Test
    void listsTheCallersInterviewsSoonestFirst() throws Exception {
        Long later = scheduled(List.of(grace, barbara), LATER);
        Long sooner = scheduled(List.of(grace), SOONER);
        scheduled(List.of(barbara), SOONER);

        mockMvc.perform(get(ASSIGNED).with(as(grace)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].id").value(contains(sooner.intValue(), later.intValue())))
                .andExpect(jsonPath("$.content[0].candidate.fullName").value("Ada Lovelace"))
                .andExpect(jsonPath("$.content[0].engineeringRole.name").value("Senior Software Developer"))
                .andExpect(jsonPath("$.content[0].templateName").value("Senior Developer"))
                .andExpect(jsonPath("$.content[0].scheduledAt").value(SOONER))
                .andExpect(jsonPath("$.content[0].durationMinutes").value(60))
                .andExpect(jsonPath("$.content[0].status").value("SCHEDULED"))
                .andExpect(jsonPath("$.content[1].interviewers[*].firstName").value(contains("Grace", "Barbara")))
                .andExpect(jsonPath("$.content[0].questions").doesNotExist())
                .andExpect(jsonPath("$.content[0].competencies").doesNotExist());
        expectAssigned(get(ASSIGNED).param("direction", "DESC"), grace, later, sooner);
        expectAssigned(get(ASSIGNED).param("sort", "updatedAt"), grace, later, sooner);
    }

    @Test
    void filtersByStatus() throws Exception {
        Long scheduled = scheduled(List.of(grace), SOONER);
        Long inProgress = scheduled(List.of(grace), LATER);
        changeStatus(inProgress, "IN_PROGRESS", 2);

        expectAssigned(get(ASSIGNED).param("status", "SCHEDULED"), grace, scheduled);
        expectAssigned(get(ASSIGNED).param("status", "IN_PROGRESS"), grace, inProgress);
        expectAssigned(get(ASSIGNED).param("status", "COMPLETED"), grace);
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRAFT", "CANCELLED"})
    void refusesAStatusInterviewersNeverSee(String status) throws Exception {
        mockMvc.perform(get(ASSIGNED).param("status", status).with(as(grace)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("status"));
    }

    @Test
    void refusesAnUnknownSortField() throws Exception {
        mockMvc.perform(get(ASSIGNED).param("sort", "createdAt").with(as(grace)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("sort"));
    }

    // Helpers

    private ResultActions workspace(Long id, Long user) throws Exception {
        return mockMvc.perform(get(PATH + "/" + id + "/workspace").with(as(user)));
    }

    private void expectAssigned(MockHttpServletRequestBuilder request, Long user, Long... ids) throws Exception {
        ResultActions result = mockMvc.perform(request.with(as(user))).andExpect(status().isOk());
        if (ids.length == 0) {
            result.andExpect(jsonPath("$.content").value(empty()));
        } else {
            result.andExpect(jsonPath("$.content[*].id").value(contains(Stream.of(ids).map(Long::intValue)
                    .toArray())));
        }
    }

    /** A scheduled interview at the given time, version 2. */
    private Long scheduled(List<Long> interviewers, String scheduledAt) throws Exception {
        Long id = create(interviewers, scheduledAt);
        changeStatus(id, "SCHEDULED", 1);
        return id;
    }

    /** A draft of 60 minutes at the given time, version 1. */
    private Long create(List<Long> interviewers, String scheduledAt) throws Exception {
        String response = hr(json(post(PATH), """
                {"candidateApplicationId": %d, "interviewTemplateId": %d, "interviewerIds": [%s]}
                """.formatted(setup.application(), setup.template(),
                interviewers.stream().map(String::valueOf).collect(Collectors.joining(", ")))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Long id = JsonPath.parse(response).read("$.id", Long.class);
        hr(json(put(PATH + "/" + id), """
                {"scheduledAt": "%s", "durationMinutes": 60, "version": 0}
                """.formatted(scheduledAt))).andExpect(status().isOk());
        return id;
    }

    private void changeStatus(Long id, String status, long version) throws Exception {
        hr(json(patch(PATH + "/" + id + "/status"), """
                {"status": "%s", "version": %d}
                """.formatted(status, version))).andExpect(status().isOk());
    }

    private ResultActions hr(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.with(csrf()).with(user(String.valueOf(hr)).roles("HR")));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static RequestPostProcessor as(Long user) {
        return user(String.valueOf(user)).roles("INTERVIEWER");
    }
}
