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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lean.techgauge.TestcontainersConfiguration;
import com.lean.techgauge.common.ConflictException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class InterviewApiTests {

    private static final String PATH = "/api/v1/interviews";
    private static final String UNKNOWN_ITEM_PATH = PATH + "/" + Long.valueOf(Long.MAX_VALUE - 1);
    private static final String FUTURE = "2030-01-15T10:00:00+01:00";
    private static final String FUTURE_UTC = "2030-01-15T09:00:00Z";
    private static final String LATER = "2030-02-01T08:30:00Z";
    private static final String PAST = "2020-01-01T10:00:00Z";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private InterviewRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private InterviewTestData data;
    private Long role;
    private Long otherRole;
    private Long java;
    private Long design;
    private Long jvmQuestion;
    private Long designQuestion;
    private Long template;
    private Long candidate;
    private Long application;
    private Long grace;
    private Long alan;
    private Long hrOnly;
    private Long inactive;

    @BeforeEach
    void setUp() {
        data = new InterviewTestData(jdbcTemplate);
        Long senior = data.seniorityLevel("SENIOR");
        role = data.role("Senior Software Developer", senior);
        otherRole = data.role("Software Architect", data.seniorityLevel("LEAD"));
        java = data.competency("Java and JVM", "BACKEND");
        design = data.competency("System Design", "ARCHITECTURE");
        jvmQuestion = data.question("JVM memory model", java, "Explain the JVM memory model.",
                "What is a happens-before edge?", "Where do escaped objects live?");
        designQuestion = data.question("Design a rate limiter", design, "Design a distributed rate limiter.");
        template = data.template("Senior Developer", role, "ACTIVE");
        data.templateCompetency(template, java, 60, true, 3, 0);
        data.templateCompetency(template, design, 40, false, null, 1);
        data.templateQuestion(template, designQuestion, 25, 0);
        data.templateQuestion(template, jvmQuestion, null, 1);
        candidate = data.candidate("Ada Lovelace", "ada@example.com");
        application = data.application(candidate, role, "NEW");
        grace = data.user("Grace", "Hopper", true, "INTERVIEWER");
        alan = data.user("Alan", "Turing", true, "INTERVIEWER", "HR");
        hrOnly = data.user("Linus", "Hr", true, "HR");
        inactive = data.user("Edsger", "Dijkstra", false, "INTERVIEWER");
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    // Authentication and authorization

    static Stream<MockHttpServletRequestBuilder> allRequests() {
        return Stream.of(
                get(PATH),
                get(UNKNOWN_ITEM_PATH),
                get(PATH + "/interviewer-options"),
                get(PATH + "/template-options").param("applicationId", "1"),
                json(post(PATH), "{\"candidateApplicationId\": 1, \"interviewTemplateId\": 1}"),
                json(put(UNKNOWN_ITEM_PATH), "{\"durationMinutes\": 60, \"version\": 0}"),
                json(put(UNKNOWN_ITEM_PATH + "/interviewers"), "{\"interviewerIds\": [], \"version\": 0}"),
                get(PATH + "/hiring-manager-options"),
                json(put(UNKNOWN_ITEM_PATH + "/hiring-managers"), "{\"hiringManagerIds\": [], \"version\": 0}"),
                json(patch(UNKNOWN_ITEM_PATH + "/status"), "{\"status\": \"CANCELLED\", \"version\": 0}"));
    }

    @ParameterizedTest
    @MethodSource("allRequests")
    void rejectsUnauthenticatedRequests(MockHttpServletRequestBuilder request) throws Exception {
        mockMvc.perform(request.with(csrf()))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        assertThat(repository.count()).isZero();
    }

    @ParameterizedTest
    @MethodSource("allRequests")
    void rejectsUsersWithoutAnApplicationRole(MockHttpServletRequestBuilder request) throws Exception {
        mockMvc.perform(request.with(csrf()).with(user("test").authorities(List.of())))
                .andExpect(status().isForbidden());
        assertThat(repository.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"INTERVIEWER", "TECHNICAL_ADMIN", "HIRING_MANAGER"})
    void onlyHrCanReadOrWriteInterviews(String applicationRole) throws Exception {
        Long id = create(createBody(application, template, null, null, List.of(grace)));
        String path = PATH + "/" + id;
        List<MockHttpServletRequestBuilder> requests = Stream.concat(Stream.of(
                        get(path),
                        get(PATH + "/template-options").param("applicationId", application.toString()),
                        json(post(PATH), createBody(application, template, null, null, List.of())),
                        json(put(path), "{\"durationMinutes\": 60, \"version\": 0}"),
                        json(put(path + "/interviewers"), "{\"interviewerIds\": [], \"version\": 0}"),
                        json(put(path + "/hiring-managers"), "{\"hiringManagerIds\": [], \"version\": 0}"),
                        json(patch(path + "/status"), "{\"status\": \"CANCELLED\", \"version\": 0}")),
                allRequests()).toList();
        for (MockHttpServletRequestBuilder request : requests) {
            mockMvc.perform(request.with(csrf()).with(user("test").roles(applicationRole)))
                    .andExpect(status().isForbidden())
                    .andExpect(content().string(not(containsString("Ada Lovelace"))));
        }
        assertThat(repository.count()).isEqualTo(1);
        mockMvc.perform(asHr(get(path))).andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    void hrRoleIsEnoughAlongsideOtherRoles() throws Exception {
        mockMvc.perform(json(post(PATH), createBody(application, template, null, null, null))
                        .with(csrf()).with(user(String.valueOf(alan)).roles("INTERVIEWER", "HR")))
                .andExpect(status().isCreated());
    }

    // Create

    @Test
    void createsADraftWithItsOwnCopyOfTheTemplate() throws Exception {
        String response = mockMvc.perform(asHr(json(post(PATH), createBody(application, template, null, null,
                        null))))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString(PATH + "/")))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.candidate.id").value(candidate))
                .andExpect(jsonPath("$.candidate.fullName").value("Ada Lovelace"))
                .andExpect(jsonPath("$.candidateApplicationId").value(application))
                .andExpect(jsonPath("$.engineeringRole.name").value("Senior Software Developer"))
                .andExpect(jsonPath("$.templateId").value(template))
                .andExpect(jsonPath("$.templateName").value("Senior Developer"))
                .andExpect(jsonPath("$.templateVersion").value(3))
                .andExpect(jsonPath("$.scheduledAt").doesNotExist())
                .andExpect(jsonPath("$.durationMinutes").value(45))
                .andExpect(jsonPath("$.interviewers").value(empty()))
                .andExpect(jsonPath("$.competencies[*].name").value(contains("Java and JVM", "System Design")))
                .andExpect(jsonPath("$.competencies[*].category").value(contains("BACKEND", "ARCHITECTURE")))
                .andExpect(jsonPath("$.competencies[*].weight").value(contains(60, 40)))
                .andExpect(jsonPath("$.competencies[0].mandatory").value(true))
                .andExpect(jsonPath("$.competencies[0].minimumScore").value(3))
                .andExpect(jsonPath("$.competencies[1].minimumScore").doesNotExist())
                .andExpect(jsonPath("$.questions[*].title")
                        .value(contains("Design a rate limiter", "JVM memory model")))
                .andExpect(jsonPath("$.questions[0].competencyId").value(design))
                .andExpect(jsonPath("$.questions[0].allocatedDurationMinutes").value(25))
                .andExpect(jsonPath("$.questions[1].allocatedDurationMinutes").doesNotExist())
                .andExpect(jsonPath("$.questions[1].questionVersionNumber").value(1))
                .andExpect(jsonPath("$.questions[1].type").value("SYSTEM_DESIGN"))
                .andExpect(jsonPath("$.questions[1].difficulty").value("EXPERT"))
                .andExpect(jsonPath("$.questions[1].estimatedDurationMinutes").value(20))
                .andExpect(jsonPath("$.version").value(0))
                .andReturn().getResponse().getContentAsString();

        assertThat(response).doesNotContain("Explain the JVM", "Answer of", "Rubric", "Scenario", "happens-before");
        Long id = JsonPath.parse(response).read("$.id", Long.class);
        assertThat(jdbcTemplate.queryForList("""
                select question_text || ' | ' || expected_answer || ' | ' || rubric_score_1 || rubric_score_5
                    || ' | ' || practical_scenario
                from interview_question where interview_id = ? order by display_order
                """, String.class, id)).containsExactly(
                "Design a distributed rate limiter. | Answer of Design a distributed rate limiter. | OneFive | Scenario",
                "Explain the JVM memory model. | Answer of Explain the JVM memory model. | OneFive | Scenario");
        assertThat(jdbcTemplate.queryForList("""
                select f.text from interview_question_follow_up f
                join interview_question q on q.id = f.interview_question_id
                where q.interview_id = ? order by f.position
                """, String.class, id))
                .containsExactly("What is a happens-before edge?", "Where do escaped objects live?");
    }

    @Test
    void createsWithATimeADurationAndInterviewersByName() throws Exception {
        mockMvc.perform(asHr(json(post(PATH), createBody(application, template, FUTURE, 75, List.of(grace, alan)))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.scheduledAt").value(FUTURE_UTC))
                .andExpect(jsonPath("$.durationMinutes").value(75))
                .andExpect(jsonPath("$.interviewers[*].lastName").value(contains("Hopper", "Turing")))
                .andExpect(jsonPath("$.interviewers[0].email").value("grace.hopper@example.com"))
                .andExpect(jsonPath("$.interviewers[*].available").value(contains(true, true)));
    }

    @Test
    void creatingAnInterviewLeavesTheApplicationAsItIs() throws Exception {
        create(createBody(application, template, null, null, null));

        assertThat(jdbcTemplate.queryForObject("select status from candidate_application where id = ?",
                String.class, application)).isEqualTo("NEW");
        assertThat(jdbcTemplate.queryForObject("select version from candidate where id = ?", Long.class, candidate))
                .isZero();
    }

    @Test
    void acceptsAnApplicationInProcess() throws Exception {
        data.setApplicationStatus(application, "IN_PROCESS");

        mockMvc.perform(asHr(json(post(PATH), createBody(application, template, null, null, null))))
                .andExpect(status().isCreated());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ON_HOLD", "HIRED", "REJECTED", "WITHDRAWN"})
    void rejectsApplicationsOnHoldOrClosed(String applicationStatus) throws Exception {
        data.setApplicationStatus(application, applicationStatus);

        mockMvc.perform(asHr(json(post(PATH), createBody(application, template, null, null, null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("on hold or closed")));
        assertThat(repository.count()).isZero();
    }

    @Test
    void rejectsAnUnknownApplicationOrTemplate() throws Exception {
        mockMvc.perform(asHr(json(post(PATH), createBody(Long.MAX_VALUE, template, null, null, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("candidateApplicationId"));
        mockMvc.perform(asHr(json(post(PATH), createBody(application, Long.MAX_VALUE, null, null, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("interviewTemplateId"));
        assertThat(repository.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRAFT", "ARCHIVED"})
    void rejectsTemplatesThatAreNotActive(String templateStatus) throws Exception {
        Long other = data.template("Other template", role, templateStatus);

        mockMvc.perform(asHr(json(post(PATH), createBody(application, other, null, null, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("interviewTemplateId"))
                .andExpect(jsonPath("$.errors[0].message").value("refers to a template that is not active"));
    }

    @Test
    void rejectsATemplateOfAnotherRole() throws Exception {
        Long other = data.template("Architecture Interview", otherRole, "ACTIVE");

        mockMvc.perform(asHr(json(post(PATH), createBody(application, other, null, null, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message")
                        .value("refers to a template for another engineering role than the application's"));
    }

    @Test
    void rejectsATemplateWithAQuestionOutsideItsCompetencies() throws Exception {
        data.moveQuestion(jvmQuestion, data.competency("Concurrency", "BACKEND"));

        mockMvc.perform(asHr(json(post(PATH), createBody(application, template, null, null, null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("must update the template first")));
        assertThat(repository.count()).isZero();
    }

    @Test
    void rejectsATimeInThePast() throws Exception {
        mockMvc.perform(asHr(json(post(PATH), createBody(application, template, PAST, null, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("scheduledAt"))
                .andExpect(jsonPath("$.errors[0].message").value("must be in the future"));
    }

    @ParameterizedTest
    @CsvSource({
            "'{\"interviewTemplateId\": 1}', candidateApplicationId",
            "'{\"candidateApplicationId\": 1}', interviewTemplateId",
            "'{\"candidateApplicationId\": 1, \"interviewTemplateId\": 1, \"durationMinutes\": 14}', durationMinutes",
            "'{\"candidateApplicationId\": 1, \"interviewTemplateId\": 1, \"durationMinutes\": 481}', durationMinutes",
            "'{\"candidateApplicationId\": 1, \"interviewTemplateId\": 1, \"interviewerIds\": [1, 2, 3, 4, 5, 6]}',"
                    + " interviewerIds",
            "'{\"candidateApplicationId\": 1, \"interviewTemplateId\": 1, \"interviewerIds\": [null]}',"
                    + " 'interviewerIds[0]'"
    })
    void validatesTheRequest(String body, String field) throws Exception {
        mockMvc.perform(asHr(json(post(PATH), body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value(field));
    }

    @Test
    void rejectsAnUnparseableTime() throws Exception {
        mockMvc.perform(asHr(json(post(PATH), """
                        {"candidateApplicationId": %d, "interviewTemplateId": %d, "scheduledAt": "tomorrow"}
                        """.formatted(application, template))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsInterviewersWhoCannotBeAssigned() throws Exception {
        mockMvc.perform(asHr(json(post(PATH),
                        createBody(application, template, null, null, List.of(grace, hrOnly, inactive, Long.MAX_VALUE)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field")
                        .value(contains("interviewerIds[1]", "interviewerIds[2]", "interviewerIds[3]")))
                .andExpect(jsonPath("$.errors[0].message")
                        .value("must refer to an active user with the INTERVIEWER role"))
                .andExpect(jsonPath("$.errors[2].message").value("does not refer to an existing user"));
        mockMvc.perform(asHr(json(post(PATH), createBody(application, template, null, null, List.of(grace, grace)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("interviewerIds"))
                .andExpect(jsonPath("$.errors[0].message").value("must not contain the same user twice"));
        assertThat(repository.count()).isZero();
    }

    // The copy

    @Test
    void keepsItsCopyWhenTheTemplateAndTheQuestionBankChange() throws Exception {
        Long id = create(createBody(application, template, null, null, null));
        String before = mockMvc.perform(asHr(get(PATH + "/" + id))).andReturn().getResponse().getContentAsString();

        data.newVersion(jvmQuestion, "A new text");
        data.retitleQuestion(jvmQuestion, "Renamed question");
        data.renameCompetency(java, "Java Platform");
        data.changeTemplate(template, "Renamed template", "ARCHIVED");

        mockMvc.perform(asHr(get(PATH + "/" + id)))
                .andExpect(content().json(before, true))
                .andExpect(jsonPath("$.templateName").value("Senior Developer"))
                .andExpect(jsonPath("$.competencies[0].name").value("Java and JVM"))
                .andExpect(jsonPath("$.questions[1].title").value("JVM memory model"));
        assertThat(jdbcTemplate.queryForObject("""
                select question_text from interview_question where interview_id = ? and question_id = ?
                """, String.class, id, jvmQuestion)).isEqualTo("Explain the JVM memory model.");
    }

    @Test
    void copiesTheQuestionVersionTheTemplateNamesNotTheNewest() throws Exception {
        data.newVersion(jvmQuestion, "A newer text");

        Long id = create(createBody(application, template, null, null, null));

        mockMvc.perform(asHr(get(PATH + "/" + id)))
                .andExpect(jsonPath("$.questions[1].questionVersionNumber").value(1))
                .andExpect(jsonPath("$.questions[1].questionVersionId").value(data.versionId(jvmQuestion, 1)));
        assertThat(jdbcTemplate.queryForObject("""
                select question_text from interview_question where interview_id = ? and question_id = ?
                """, String.class, id, jvmQuestion)).isEqualTo("Explain the JVM memory model.");
    }

    // Update

    @Test
    void reschedulesADraft() throws Exception {
        Long id = create(createBody(application, template, null, null, null));

        update(id, FUTURE, 60, 0)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scheduledAt").value(FUTURE_UTC))
                .andExpect(jsonPath("$.durationMinutes").value(60))
                .andExpect(jsonPath("$.version").value(1));
        update(id, null, 60, 1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scheduledAt").doesNotExist());
    }

    @Test
    void aScheduledInterviewKeepsATimeInTheFuture() throws Exception {
        Long id = scheduled();

        update(id, null, 60, 2)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("scheduledAt"))
                .andExpect(jsonPath("$.errors[0].message").value("is required for a scheduled interview"));
        update(id, PAST, 60, 2)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("must be in the future"));
        update(id, LATER, 90, 2)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scheduledAt").value(LATER))
                .andExpect(jsonPath("$.status").value("SCHEDULED"));
    }

    @Test
    void anUnchangedTimeMayHavePassed() throws Exception {
        Long id = scheduled();
        jdbcTemplate.update("update interview set scheduled_at = ? where id = ?",
                Timestamp.from(Instant.parse(PAST)), id);

        update(id, PAST, 50, 2)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.durationMinutes").value(50));
    }

    @Test
    void aScheduledInterviewCanStillBeArrangedWhileTheApplicationIsOnHold() throws Exception {
        Long id = scheduled();
        data.setApplicationStatus(application, "ON_HOLD");

        update(id, LATER, 60, 2).andExpect(status().isOk()).andExpect(jsonPath("$.scheduledAt").value(LATER));
        replaceInterviewers(id, List.of(alan), 3)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.interviewers[0].lastName").value("Turing"));
        changeStatus(id, "IN_PROGRESS", 4)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("on hold or closed")));
    }

    @Test
    void allowsSeveralInterviewsForOneApplicationAndTemplate() throws Exception {
        Long first = create(createBody(application, template, null, null, null));
        changeStatus(first, "CANCELLED", 0).andExpect(status().isOk());

        create(createBody(application, template, null, null, null));
        create(createBody(application, template, null, null, null));

        assertThat(repository.count()).isEqualTo(3);
    }

    @ParameterizedTest
    @ValueSource(strings = {"IN_PROGRESS", "COMPLETED", "CANCELLED"})
    void onlyDraftsAndScheduledInterviewsCanBeChanged(String interviewStatus) throws Exception {
        Long id = create(createBody(application, template, FUTURE, null, List.of(grace)));
        jdbcTemplate.update("update interview set status = ? where id = ?", interviewStatus, id);

        update(id, LATER, 60, 0)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Only draft and scheduled interviews can be changed."));
        replaceInterviewers(id, List.of(alan), 0)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Only draft and scheduled interviews can be changed."));
    }

    @Test
    void rejectsChangesBasedOnAnOutdatedVersion() throws Exception {
        Long id = create(createBody(application, template, null, null, null));
        update(id, FUTURE, 60, 0).andExpect(status().isOk());

        update(id, LATER, 60, 0)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value(ConflictException.STALE_VERSION_TYPE.toString()));
        replaceInterviewers(id, List.of(grace), 0)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value(ConflictException.STALE_VERSION_TYPE.toString()));
        changeStatus(id, "CANCELLED", 0)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value(ConflictException.STALE_VERSION_TYPE.toString()));
    }

    @Test
    void reportsUnknownInterviews() throws Exception {
        mockMvc.perform(asHr(get(UNKNOWN_ITEM_PATH))).andExpect(status().isNotFound());
        mockMvc.perform(asHr(json(put(UNKNOWN_ITEM_PATH), "{\"durationMinutes\": 60, \"version\": 0}")))
                .andExpect(status().isNotFound());
    }

    // Interviewers

    @Test
    void replacesTheInterviewersAndKeepsTheAssignmentTimeOfThoseWhoStay() throws Exception {
        Long id = create(createBody(application, template, null, null, List.of(grace, alan)));
        jdbcTemplate.update("update interview_interviewer set assigned_at = ? where interview_id = ?",
                Timestamp.from(Instant.parse(PAST)), id);
        Long another = data.user("Barbara", "Liskov", true, "INTERVIEWER");

        replaceInterviewers(id, List.of(another, grace), 0)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.interviewers[*].lastName").value(contains("Hopper", "Liskov")))
                .andExpect(jsonPath("$.version").value(1));

        assertThat(jdbcTemplate.queryForList("""
                select user_id || ' ' || (assigned_at = ?) from interview_interviewer where interview_id = ?
                """, String.class, Timestamp.from(Instant.parse(PAST)), id))
                .containsExactlyInAnyOrder(grace + " true", another + " false");
    }

    @Test
    void keepsAssignedUsersWhoAreNoLongerAvailableButAddsOnlyAvailableOnes() throws Exception {
        Long id = create(createBody(application, template, null, null, List.of(grace)));
        data.setUserActive(grace, false);

        mockMvc.perform(asHr(get(PATH + "/" + id)))
                .andExpect(jsonPath("$.interviewers[0].available").value(false));
        replaceInterviewers(id, List.of(grace, alan), 0)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.interviewers[*].available").value(contains(false, true)));
        replaceInterviewers(id, List.of(alan, inactive), 1)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("interviewerIds[1]"));
    }

    @Test
    void aScheduledInterviewKeepsAnInterviewer() throws Exception {
        Long id = scheduled();

        replaceInterviewers(id, List.of(), 2)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("interviewerIds"));
        Long draft = create(createBody(application, template, null, null, List.of(grace)));
        replaceInterviewers(draft, List.of(), 0)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.interviewers").value(empty()));
    }

    // Status

    @Test
    void followsTheLifecycleToCompletion() throws Exception {
        Long id = create(createBody(application, template, FUTURE, null, List.of(grace)));

        changeStatus(id, "SCHEDULED", 0).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SCHEDULED"));
        changeStatus(id, "IN_PROGRESS", 1).andExpect(status().isOk());
        changeStatus(id, "COMPLETED", 2).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(3));
        changeStatus(id, "CANCELLED", 3)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("An interview cannot change from COMPLETED to CANCELLED."));
    }

    @Test
    void cancelsADraftWithoutATime() throws Exception {
        Long id = create(createBody(application, template, null, null, null));

        changeStatus(id, "CANCELLED", 0).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @ParameterizedTest
    @CsvSource({
            "DRAFT, IN_PROGRESS",
            "DRAFT, COMPLETED",
            "SCHEDULED, DRAFT",
            "SCHEDULED, COMPLETED",
            "IN_PROGRESS, SCHEDULED",
            "CANCELLED, DRAFT",
            "CANCELLED, SCHEDULED"
    })
    void rejectsTransitionsOutsideTheLifecycle(String from, String to) throws Exception {
        Long id = create(createBody(application, template, FUTURE, null, List.of(grace)));
        jdbcTemplate.update("update interview set status = ? where id = ?", from, id);

        changeStatus(id, to, 0)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("An interview cannot change from %s to %s.".formatted(from, to)));
    }

    @Test
    void settingTheCurrentStatusChangesNothing() throws Exception {
        Long id = create(createBody(application, template, null, null, null));

        changeStatus(id, "DRAFT", 0).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(0));
    }

    @Test
    void schedulingNeedsATimeInTheFutureAndAvailableInterviewers() throws Exception {
        Long id = create(createBody(application, template, null, null, null));
        changeStatus(id, "SCHEDULED", 0)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("An interview needs a time in the future to be scheduled."));

        update(id, FUTURE, 60, 0).andExpect(status().isOk());
        changeStatus(id, "SCHEDULED", 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("An interview needs at least one interviewer to be scheduled."));

        replaceInterviewers(id, List.of(grace, alan), 1).andExpect(status().isOk());
        data.setUserActive(alan, false);
        changeStatus(id, "SCHEDULED", 2)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("Every interviewer must be an active user")));

        data.setUserActive(alan, true);
        jdbcTemplate.update("update interview set scheduled_at = ? where id = ?",
                Timestamp.from(Instant.parse(PAST)), id);
        changeStatus(id, "SCHEDULED", 2)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("An interview needs a time in the future to be scheduled."));
    }

    @ParameterizedTest
    @CsvSource({
            "DRAFT, SCHEDULED",
            "SCHEDULED, IN_PROGRESS"
    })
    void anInterviewMovesForwardOnlyWhileTheApplicationIsInProgress(String from, String to) throws Exception {
        Long id = create(createBody(application, template, FUTURE, null, List.of(grace)));
        jdbcTemplate.update("update interview set status = ? where id = ?", from, id);
        data.setApplicationStatus(application, "ON_HOLD");

        changeStatus(id, to, 0)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("on hold or closed")));
        changeStatus(id, "CANCELLED", 0).andExpect(status().isOk());
    }

    // List

    @Test
    void listsByTimeWithInterviewsWithoutATimeLast() throws Exception {
        Long draft = create(createBody(application, template, null, null, null));
        Long later = create(createBody(application, template, LATER, null, List.of(alan)));
        Long sooner = create(createBody(application, template, FUTURE, null, List.of(grace)));

        mockMvc.perform(asHr(get(PATH)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id").value(contains(sooner.intValue(), later.intValue(),
                        draft.intValue())))
                .andExpect(jsonPath("$.content[0].candidate.fullName").value("Ada Lovelace"))
                .andExpect(jsonPath("$.content[0].engineeringRole.name").value("Senior Software Developer"))
                .andExpect(jsonPath("$.content[0].templateName").value("Senior Developer"))
                .andExpect(jsonPath("$.content[0].interviewers[0].lastName").value("Hopper"))
                .andExpect(jsonPath("$.content[0].competencies").doesNotExist())
                .andExpect(jsonPath("$.content[0].questions").doesNotExist());
    }

    @Test
    void listsInterviewsWithoutATimeLastAlsoWhenDescending() throws Exception {
        Long draft = create(createBody(application, template, null, null, null));
        Long sooner = create(createBody(application, template, FUTURE, null, null));
        Long later = create(createBody(application, template, LATER, null, null));

        expectIds(get(PATH).param("direction", "DESC"), later, sooner, draft);
        expectIds(get(PATH).param("sort", "scheduledAt").param("direction", "ASC"), sooner, later, draft);
    }

    @Test
    void filtersTheList() throws Exception {
        Long otherCandidate = data.candidate("Charles Babbage", "charles@example.com");
        Long otherApplication = data.application(otherCandidate, role, "IN_PROCESS");
        Long draft = create(createBody(application, template, null, null, List.of(grace)));
        Long sooner = create(createBody(application, template, FUTURE, null, List.of(alan)));
        Long later = create(createBody(otherApplication, template, LATER, null, List.of(grace, alan)));
        changeStatus(sooner, "SCHEDULED", 0).andExpect(status().isOk());

        expectIds(get(PATH).param("status", "SCHEDULED"), sooner);
        expectIds(get(PATH).param("candidateId", otherCandidate.toString()), later);
        expectIds(get(PATH).param("interviewerUserId", grace.toString()), later, draft);
        expectIds(get(PATH).param("from", "2030-01-20T00:00:00Z"), later);
        expectIds(get(PATH).param("to", LATER), sooner);
        expectIds(get(PATH).param("from", FUTURE_UTC).param("to", LATER), sooner);
        expectIds(get(PATH).param("sort", "createdAt").param("direction", "DESC"), later, sooner, draft);
    }

    @Test
    void rejectsInvalidListParameters() throws Exception {
        mockMvc.perform(asHr(get(PATH).param("sort", "templateName")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("sort"));
        mockMvc.perform(asHr(get(PATH).param("from", LATER).param("to", FUTURE_UTC)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("to"));
        mockMvc.perform(asHr(get(PATH).param("status", "PLANNED"))).andExpect(status().isBadRequest());
    }

    // Options

    @Test
    void offersActiveInterviewersByName() throws Exception {
        data.user("Barbara", "Liskov", true, "INTERVIEWER", "TECHNICAL_ADMIN");

        mockMvc.perform(asHr(get(PATH + "/interviewer-options")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].lastName").value(contains("Hopper", "Liskov", "Turing")))
                .andExpect(jsonPath("$[0].id").value(grace))
                .andExpect(jsonPath("$[0].firstName").value("Grace"))
                .andExpect(jsonPath("$[0].email").value("grace.hopper@example.com"))
                .andExpect(jsonPath("$[0].roles").doesNotExist());
    }

    @Test
    void offersTheActiveTemplatesOfTheApplicationsRoleByName() throws Exception {
        Long another = data.template("Another active", role, "ACTIVE");
        data.template("A draft", role, "DRAFT");
        data.template("An archived one", role, "ARCHIVED");
        data.template("Architecture Interview", otherRole, "ACTIVE");

        mockMvc.perform(asHr(get(PATH + "/template-options").param("applicationId", application.toString())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name").value(contains("Another active", "Senior Developer")))
                .andExpect(jsonPath("$[0].id").value(another))
                .andExpect(jsonPath("$[1].durationMinutes").value(45))
                .andExpect(jsonPath("$[1].version").value(3))
                .andExpect(jsonPath("$[1].competencies").doesNotExist());
        mockMvc.perform(asHr(get(PATH + "/template-options").param("applicationId", String.valueOf(Long.MAX_VALUE))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("applicationId"));
        mockMvc.perform(asHr(get(PATH + "/template-options"))).andExpect(status().isBadRequest());
    }

    // Hiring managers (Step 43, RPT P4, P5)

    @Test
    void assignsHiringManagersByNameAndKeepsTheAssignmentTimeOfThoseWhoStay() throws Exception {
        Long id = create(createBody(application, template, null, null, List.of(grace)));
        mockMvc.perform(asHr(get(PATH + "/" + id))).andExpect(jsonPath("$.hiringManagers").value(empty()));
        Long hana = data.user("Hana", "Lee", true, "HIRING_MANAGER");
        Long ivan = data.user("Ivan", "Adams", true, "HIRING_MANAGER", "HR");

        replaceHiringManagers(id, List.of(hana, ivan), 0)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hiringManagers[*].lastName").value(contains("Adams", "Lee")))
                .andExpect(jsonPath("$.hiringManagers[*].available").value(contains(true, true)))
                .andExpect(jsonPath("$.hiringManagers[0].email").value("ivan.adams@example.com"))
                .andExpect(jsonPath("$.interviewers[*].lastName").value(contains("Hopper")))
                .andExpect(jsonPath("$.version").value(1));
        jdbcTemplate.update("update interview_hiring_manager set assigned_at = ? where interview_id = ?",
                Timestamp.from(Instant.parse(PAST)), id);
        replaceHiringManagers(id, List.of(hana), 1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hiringManagers[*].lastName").value(contains("Lee")))
                .andExpect(jsonPath("$.version").value(2));
        assertThat(jdbcTemplate.queryForList("""
                select user_id || ' ' || (assigned_at = ?) from interview_hiring_manager where interview_id = ?
                """, String.class, Timestamp.from(Instant.parse(PAST)), id)).containsExactly(hana + " true");
        // The same list again keeps the version
        replaceHiringManagers(id, List.of(hana), 2).andExpect(jsonPath("$.version").value(2));
        replaceHiringManagers(id, List.of(), 2)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hiringManagers").value(empty()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"SCHEDULED", "IN_PROGRESS", "COMPLETED"})
    void assignsHiringManagersInAnyStatusButCancelled(String status) throws Exception {
        Long id = create(createBody(application, template, null, null, List.of(grace)));
        jdbcTemplate.update("update interview set status = ?, scheduled_at = now() where id = ?", status, id);
        Long hana = data.user("Hana", "Lee", true, "HIRING_MANAGER");

        replaceHiringManagers(id, List.of(hana), 0).andExpect(status().isOk());
        jdbcTemplate.update("update interview set status = 'CANCELLED' where id = ?", id);
        replaceHiringManagers(id, List.of(), 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "The hiring managers of a cancelled interview cannot be changed."));
    }

    @Test
    void assignsOnlyActiveUsersWithTheHiringManagerRoleAndKeepsThoseWhoLostIt() throws Exception {
        Long id = create(createBody(application, template, null, null, List.of(grace)));
        Long hana = data.user("Hana", "Lee", true, "HIRING_MANAGER");
        Long gone = data.user("Gina", "Gone", false, "HIRING_MANAGER");

        replaceHiringManagers(id, List.of(hrOnly, gone, Long.MAX_VALUE - 5), 0)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains(
                        "hiringManagerIds[0]", "hiringManagerIds[1]", "hiringManagerIds[2]")))
                .andExpect(jsonPath("$.errors[0].message").value(
                        "must refer to an active user with the HIRING_MANAGER role"))
                .andExpect(jsonPath("$.errors[2].message").value("does not refer to an existing user"));
        replaceHiringManagers(id, List.of(hana, hana), 0)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("hiringManagerIds"));
        replaceHiringManagers(id, List.of(1L, 2L, 3L, 4L, 5L, 6L), 0)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("hiringManagerIds"));

        replaceHiringManagers(id, List.of(hana), 0).andExpect(status().isOk());
        data.setUserActive(hana, false);
        mockMvc.perform(asHr(get(PATH + "/" + id)))
                .andExpect(jsonPath("$.hiringManagers[0].available").value(false));
        // Kept while assigned, never added again once removed
        replaceHiringManagers(id, List.of(hana), 1).andExpect(status().isOk());
        replaceHiringManagers(id, List.of(), 1).andExpect(status().isOk());
        replaceHiringManagers(id, List.of(hana), 2).andExpect(status().isBadRequest());
    }

    @Test
    void refusesAnOutdatedVersionOfTheInterview() throws Exception {
        Long id = create(createBody(application, template, null, null, List.of(grace)));
        Long hana = data.user("Hana", "Lee", true, "HIRING_MANAGER");
        update(id, FUTURE, 60, 0).andExpect(status().isOk());

        replaceHiringManagers(id, List.of(hana), 0)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("urn:techgauge:problem:stale-version"));
        mockMvc.perform(asHr(json(put(UNKNOWN_ITEM_PATH + "/hiring-managers"),
                "{\"hiringManagerIds\": [], \"version\": 0}"))).andExpect(status().isNotFound());
    }

    @Test
    void offersTheActiveHiringManagersByName() throws Exception {
        Long hana = data.user("Hana", "Lee", true, "HIRING_MANAGER");
        Long ivan = data.user("Ivan", "Adams", true, "HIRING_MANAGER", "HR");
        data.user("Gina", "Gone", false, "HIRING_MANAGER");

        mockMvc.perform(asHr(get(PATH + "/hiring-manager-options")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(contains(ivan.intValue(), hana.intValue())))
                .andExpect(jsonPath("$[0].email").value("ivan.adams@example.com"));
    }

    // Helpers

    private ResultActions replaceHiringManagers(Long id, List<Long> userIds, long version) throws Exception {
        return mockMvc.perform(asHr(json(put(PATH + "/" + id + "/hiring-managers"), """
                {"hiringManagerIds": %s, "version": %d}
                """.formatted(ids(userIds), version))));
    }

    private void expectIds(MockHttpServletRequestBuilder request, Long... ids) throws Exception {
        mockMvc.perform(asHr(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id").value(contains(Stream.of(ids).map(Long::intValue)
                        .toArray())));
    }

    /** A scheduled interview with Grace Hopper, at version 2. */
    private Long scheduled() throws Exception {
        Long id = create(createBody(application, template, null, null, List.of(grace)));
        update(id, FUTURE, 60, 0).andExpect(status().isOk());
        changeStatus(id, "SCHEDULED", 1).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(2));
        return id;
    }

    private Long create(String body) throws Exception {
        String response = mockMvc.perform(asHr(json(post(PATH), body)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.parse(response).read("$.id", Long.class);
    }

    private ResultActions update(Long id, String scheduledAt, int durationMinutes, long version) throws Exception {
        return mockMvc.perform(asHr(json(put(PATH + "/" + id), """
                {"scheduledAt": %s, "durationMinutes": %d, "version": %d}
                """.formatted(quoted(scheduledAt), durationMinutes, version))));
    }

    private ResultActions replaceInterviewers(Long id, List<Long> userIds, long version) throws Exception {
        return mockMvc.perform(asHr(json(put(PATH + "/" + id + "/interviewers"), """
                {"interviewerIds": %s, "version": %d}
                """.formatted(ids(userIds), version))));
    }

    private ResultActions changeStatus(Long id, String status, long version) throws Exception {
        return mockMvc.perform(asHr(json(patch(PATH + "/" + id + "/status"), """
                {"status": "%s", "version": %d}
                """.formatted(status, version))));
    }

    private static String createBody(Long application, Long template, String scheduledAt, Integer duration,
            List<Long> interviewers) {
        return """
                {"candidateApplicationId": %d, "interviewTemplateId": %d, "scheduledAt": %s, "durationMinutes": %s,
                 "interviewerIds": %s}
                """.formatted(application, template, quoted(scheduledAt), duration,
                interviewers == null ? "null" : ids(interviewers));
    }

    private static String ids(List<Long> ids) {
        return ids.stream().map(String::valueOf).collect(Collectors.joining(", ", "[", "]"));
    }

    private static String quoted(String value) {
        return value == null ? "null" : "\"" + value + "\"";
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private MockHttpServletRequestBuilder asHr(MockHttpServletRequestBuilder request) {
        return request.with(csrf()).with(user(String.valueOf(hrOnly)).roles("HR"));
    }
}
