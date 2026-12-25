package com.lean.techgauge.template;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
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
import com.lean.techgauge.common.TestActors;
import java.util.Arrays;
import java.util.List;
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
class InterviewTemplateApiTests {

    private static final String PATH = "/api/v1/interview-templates";
    private static final String UNKNOWN_ITEM_PATH = PATH + "/" + Long.valueOf(Long.MAX_VALUE - 1);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private InterviewTemplateRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private TemplateTestData data;
    private Long senior;
    private Long java;
    private Long spring;
    private Long security;
    private Long role;
    private Long gc;
    private Long threads;
    private Long transactions;
    private Long injection;

    /**
     * A senior role with Java (50, mandatory, minimum 3), Spring (30) and a deactivated competency (20); active
     * questions for Java (two), Spring and Security, which the role does not have.
     */
    @BeforeEach
    void setUp() {
        actors = new TestActors(jdbcTemplate);
        admin = actors.technicalAdministrator();
        data = new TemplateTestData(jdbcTemplate);
        senior = data.seniorityLevel("SENIOR");
        java = data.competency("Java and JVM", true);
        spring = data.competency("Spring Framework", true);
        security = data.competency("Security", true);
        Long legacy = data.competency("Legacy", false);
        role = data.role("Senior Java Developer", senior, true);
        data.roleCompetency(role, java, 50, true, 3, 0);
        data.roleCompetency(role, legacy, 20, false, null, 1);
        data.roleCompetency(role, spring, 30, false, null, 2);
        gc = data.question("Garbage collection", java, "ACTIVE");
        threads = data.question("Virtual threads", java, "ACTIVE");
        transactions = data.question("Transactions", spring, "ACTIVE");
        injection = data.question("Injection", security, "ACTIVE");
    }

    private TestActors actors;
    private String admin;

    @AfterEach
    void cleanUp() {
        data.deleteAll();
        actors.deleteAll();
    }

    // Authentication and authorization

    static Stream<MockHttpServletRequestBuilder> allRequests() {
        Long missing = Long.valueOf(Long.MAX_VALUE - 2);
        return Stream.of(
                get(PATH),
                get(UNKNOWN_ITEM_PATH),
                json(post(PATH), createBody("Screening", missing)),
                json(put(UNKNOWN_ITEM_PATH), updateBody("Screening", missing, 60, 0)),
                json(patch(UNKNOWN_ITEM_PATH + "/status"), "{\"status\": \"ACTIVE\", \"version\": 0}"),
                json(put(UNKNOWN_ITEM_PATH + "/competencies"), "{\"competencies\": [], \"version\": 0}"),
                json(put(UNKNOWN_ITEM_PATH + "/questions"), "{\"questions\": [], \"version\": 0}"));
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
    @ValueSource(strings = {"HR", "INTERVIEWER", "HIRING_MANAGER"})
    void onlyTechnicalAdminsCanReadOrWriteTemplates(String applicationRole) throws Exception {
        Long id = createTemplate("Screening");
        List<MockHttpServletRequestBuilder> requests = Stream.concat(
                Stream.of(get(PATH + "/" + id)), allRequests()).toList();
        for (MockHttpServletRequestBuilder request : requests) {
            mockMvc.perform(request.with(csrf()).with(user("test").roles(applicationRole)))
                    .andExpect(status().isForbidden());
        }
        assertThat(repository.count()).isEqualTo(1);
    }

    // Create and update

    @Test
    void createsADraftWithTheActiveCompetenciesOfItsRoleAndItsDefaultDuration() throws Exception {
        String location = mockMvc.perform(asAdmin(json(post(PATH), createBody(" Screening ", role))))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn().getResponse().getHeader("Location");

        mockMvc.perform(asAdmin(get(location)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Screening"))
                .andExpect(jsonPath("$.description").doesNotExist())
                .andExpect(jsonPath("$.engineeringRole.name").value("Senior Java Developer"))
                .andExpect(jsonPath("$.seniorityLevel.code").value("SENIOR"))
                .andExpect(jsonPath("$.durationMinutes").value(90))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.competencies[*].competency.name")
                        .value(contains("Java and JVM", "Spring Framework")))
                .andExpect(jsonPath("$.competencies[0].weight").value(50))
                .andExpect(jsonPath("$.competencies[0].mandatory").value(true))
                .andExpect(jsonPath("$.competencies[0].minimumScore").value(3))
                .andExpect(jsonPath("$.competencies[1].minimumScore").doesNotExist())
                .andExpect(jsonPath("$.totalWeight").value(80))
                .andExpect(jsonPath("$.questions").isEmpty())
                .andExpect(jsonPath("$.activationIssues").value(contains(
                        "the competency weights total 80 instead of 100",
                        "it has no questions",
                        "the competency Java and JVM has no questions",
                        "the competency Spring Framework has no questions")));
    }

    @Test
    void usesTheGivenDurationAndReportsEveryInvalidField() throws Exception {
        mockMvc.perform(asAdmin(json(post(PATH), """
                        {"name": "Screening", "engineeringRoleId": %d, "durationMinutes": 45}
                        """.formatted(role))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.durationMinutes").value(45));
        mockMvc.perform(asAdmin(json(post(PATH), """
                        {"name": " ", "durationMinutes": 14}
                        """)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("durationMinutes", "engineeringRoleId", "name")));
        mockMvc.perform(asAdmin(json(post(PATH), """
                        {"name": "Other", "engineeringRoleId": %d, "durationMinutes": 481}
                        """.formatted(role))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("durationMinutes")));
    }

    @Test
    void requiresAnExistingActiveRole() throws Exception {
        Long inactive = data.role("Retired role", senior, false);

        for (Long candidate : List.of(inactive, Long.valueOf(Long.MAX_VALUE - 9))) {
            mockMvc.perform(asAdmin(json(post(PATH), createBody("Screening", candidate))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[*].field").value(contains("engineeringRoleId")));
        }
        assertThat(repository.count()).isZero();
    }

    @Test
    void updatesTheTemplateWithoutChangingItsCompetencies() throws Exception {
        Long id = createTemplate("Screening");
        Long architect = data.role("Software Architect", senior, true);

        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), """
                        {"name": "Technical screening", "description": " Thirty minutes. ",
                         "engineeringRoleId": %d, "durationMinutes": 30, "version": 0}
                        """.formatted(architect))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Technical screening"))
                .andExpect(jsonPath("$.description").value("Thirty minutes."))
                .andExpect(jsonPath("$.engineeringRole.name").value("Software Architect"))
                .andExpect(jsonPath("$.durationMinutes").value(30))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.competencies.length()").value(2));
    }

    @Test
    void keepsADeactivatedRoleButDoesNotAllowSelectingOne() throws Exception {
        Long id = createTemplate("Screening");
        data.deactivateRole(role);
        Long retired = data.role("Retired role", senior, false);

        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), updateBody("Screening", role, 60, 0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.engineeringRole.active").value(false))
                .andExpect(jsonPath("$.activationIssues[0]")
                        .value("the engineering role Senior Java Developer is inactive"));
        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), updateBody("Screening", retired, 60, 1))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("engineeringRoleId")));
    }

    @Test
    void rejectsChangesBasedOnAnOutdatedVersionAndUnknownTemplates() throws Exception {
        Long id = createTemplate("Screening");
        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), updateBody("Renamed", role, 60, 0))))
                .andExpect(status().isOk());

        for (MockHttpServletRequestBuilder request : List.of(
                json(put(PATH + "/" + id), updateBody("Again", role, 60, 0)),
                json(put(PATH + "/" + id + "/competencies"), "{\"competencies\": [], \"version\": 0}"),
                json(put(PATH + "/" + id + "/questions"), "{\"questions\": [], \"version\": 0}"),
                json(patch(PATH + "/" + id + "/status"), "{\"status\": \"ARCHIVED\", \"version\": 0}"))) {
            mockMvc.perform(asAdmin(request))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.type").value(ConflictException.STALE_VERSION_TYPE.toString()));
        }
        mockMvc.perform(asAdmin(get(UNKNOWN_ITEM_PATH))).andExpect(status().isNotFound());
        mockMvc.perform(asAdmin(json(put(UNKNOWN_ITEM_PATH), updateBody("Again", role, 60, 0))))
                .andExpect(status().isNotFound());
    }

    @Test
    void namesAreUniqueAmongTemplatesThatAreNotArchivedIgnoringCase() throws Exception {
        Long first = readyTemplate("Screening");
        mockMvc.perform(asAdmin(json(post(PATH), createBody("SCREENING", role))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A template named SCREENING is already in use."));
        Long other = createTemplate("Other");
        mockMvc.perform(asAdmin(json(put(PATH + "/" + other), updateBody("screening", role, 60, 0))))
                .andExpect(status().isConflict());

        changeStatus(first, "ARCHIVED", 2).andExpect(status().isOk());
        createTemplate("screening");
        changeStatus(first, "ACTIVE", 3)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A template named Screening is already in use."));
    }

    @Test
    void archivedTemplatesAreReadOnlyUntilReactivated() throws Exception {
        Long id = readyTemplate("Screening");
        changeStatus(id, "ARCHIVED", 2)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activationIssues").value(empty()));

        for (MockHttpServletRequestBuilder request : List.of(
                json(put(PATH + "/" + id), updateBody("Renamed", role, 60, 3)),
                json(put(PATH + "/" + id + "/competencies"), "{\"competencies\": [], \"version\": 3}"),
                json(put(PATH + "/" + id + "/questions"), "{\"questions\": [], \"version\": 3}"))) {
            mockMvc.perform(asAdmin(request))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail").value("An archived template cannot be changed. Reactivate it first."));
        }
        changeStatus(id, "ACTIVE", 3).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void acceptsNamesAndDescriptionsUpToTheirLimits() throws Exception {
        String name = "N".repeat(100);
        String description = "D".repeat(2000);
        mockMvc.perform(asAdmin(json(post(PATH), """
                        {"name": "%s", "description": "%s", "engineeringRoleId": %d}
                        """.formatted(name, description, role))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value(name));
        mockMvc.perform(asAdmin(json(post(PATH), """
                        {"name": "%sN", "description": "%sD", "engineeringRoleId": %d}
                        """.formatted(name, description, role))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("description", "name")));
    }

    // Competencies

    @Test
    void acceptsWeightsTotallingExactly100ButNotMore() throws Exception {
        Long id = createTemplate("Screening");

        replaceCompetencies(id, 0, competency(java, 61, true, 3), competency(spring, 40, false, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("competencies")))
                .andExpect(jsonPath("$.errors[0].message").value("weights must not total more than 100; they total 101"));
        replaceCompetencies(id, 0, competency(java, 60, true, 3), competency(spring, 40, false, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalWeight").value(100));
    }

    @Test
    void acceptsUpTo50Competencies() throws Exception {
        Long id = createTemplate("Screening");
        String[] items = new String[51];
        for (int index = 0; index < items.length; index++) {
            items[index] = competency(data.competency("Competency " + index, true), 1, false, null);
        }

        replaceCompetencies(id, 0, items)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("competencies")));
        replaceCompetencies(id, 0, Arrays.copyOf(items, 50))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.competencies.length()").value(50));
    }

    @Test
    void replacesTheCompetencySetInTheRequestedOrder() throws Exception {
        Long id = createTemplate("Screening");

        replaceCompetencies(id, 0, competency(spring, 40, false, null), competency(java, 60, true, 4))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.competencies[*].competency.name")
                        .value(contains("Spring Framework", "Java and JVM")))
                .andExpect(jsonPath("$.competencies[1].minimumScore").value(4))
                .andExpect(jsonPath("$.totalWeight").value(100))
                .andExpect(jsonPath("$.version").value(1));
        replaceCompetencies(id, 1, competency(spring, 40, false, null), competency(java, 50, true, 4))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2));
    }

    @Test
    void reportsEveryInvalidCompetency() throws Exception {
        Long id = createTemplate("Screening");
        Long inactive = data.competency("Retired", false);

        replaceCompetencies(id, 0,
                competency(java, 60, false, 3),
                competency(java, 10, false, null),
                competency(Long.valueOf(Long.MAX_VALUE - 3), 10, false, null),
                competency(inactive, 30, false, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains(
                        "competencies[0].minimumScore",
                        "competencies[1].competencyId",
                        "competencies[2].competencyId",
                        "competencies[3].competencyId",
                        "competencies")));
    }

    @ParameterizedTest
    @CsvSource({
            "0,   ,  competencies[0].weight",
            "101, ,  competencies[0].weight",
            "50,  0, competencies[0].minimumScore",
            "50,  6, competencies[0].minimumScore"
    })
    void rejectsCompetencyValuesOutsideTheirRanges(int weight, Integer minimumScore, String field) throws Exception {
        Long id = createTemplate("Screening");
        replaceCompetencies(id, 0, competency(java, weight, true, minimumScore))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains(field)));
    }

    @Test
    void keepsACompetencyThatWasDeactivatedAfterItWasSelected() throws Exception {
        Long id = createTemplate("Screening");
        data.deactivateCompetency(spring);

        replaceCompetencies(id, 0, competency(java, 60, true, 3), competency(spring, 40, false, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.competencies[1].competency.active").value(false));
    }

    // Questions

    @Test
    void replacesTheQuestionsInOrderWithTheirCurrentVersions() throws Exception {
        Long id = createTemplate("Screening");

        replaceQuestions(id, 0, question(transactions, null, 20), question(gc, null, null),
                question(threads, null, 15))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[*].title")
                        .value(contains("Transactions", "Garbage collection", "Virtual threads")))
                .andExpect(jsonPath("$.questions[0].competency.name").value("Spring Framework"))
                .andExpect(jsonPath("$.questions[0].competencyInTemplate").value(true))
                .andExpect(jsonPath("$.questions[0].type").value("THEORETICAL"))
                .andExpect(jsonPath("$.questions[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.questions[0].versionNumber").value(1))
                .andExpect(jsonPath("$.questions[0].newerVersionAvailable").value(false))
                .andExpect(jsonPath("$.questions[0].allocatedDurationMinutes").value(20))
                .andExpect(jsonPath("$.questions[1].allocatedDurationMinutes").doesNotExist())
                .andExpect(jsonPath("$.questions[0].expectedAnswer").doesNotExist())
                .andExpect(jsonPath("$.totalAllocatedMinutes").value(35))
                .andExpect(jsonPath("$.competencies[0].questionCount").value(2))
                .andExpect(jsonPath("$.competencies[1].questionCount").value(1))
                .andExpect(jsonPath("$.version").value(1));
    }

    @Test
    void reportsEveryInvalidQuestion() throws Exception {
        Long id = createTemplate("Screening");
        Long draft = data.question("Draft question", java, "DRAFT");
        Long oldVersion = data.versionId(threads, 1);
        data.newVersion(threads);

        replaceQuestions(id, 0,
                question(gc, null, null),
                question(gc, null, null),
                question(Long.valueOf(Long.MAX_VALUE - 4), null, null),
                question(draft, null, null),
                question(injection, null, null),
                question(threads, oldVersion, null),
                question(transactions, data.versionId(gc, 1), null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains(
                        "questions[1].questionId",
                        "questions[2].questionId",
                        "questions[3].questionId",
                        "questions[4].questionId",
                        "questions[5].questionVersionId",
                        "questions[6].questionVersionId")))
                .andExpect(jsonPath("$.errors[2].message").value("refers to a question that is not active"))
                .andExpect(jsonPath("$.errors[3].message")
                        .value("belongs to a competency that is not in the template"));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 121})
    void rejectsAllocatedDurationsOutsideTheirRange(int minutes) throws Exception {
        Long id = createTemplate("Screening");
        replaceQuestions(id, 0, question(gc, null, minutes))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("questions[0].allocatedDurationMinutes")));
    }

    @Test
    void keepsTheSelectedQuestionVersionUntilItIsUpdated() throws Exception {
        Long id = createTemplate("Screening");
        replaceQuestions(id, 0, question(gc, null, null)).andExpect(status().isOk());
        Long first = data.versionId(gc, 1);
        Long second = data.newVersion(gc);

        mockMvc.perform(asAdmin(get(PATH + "/" + id)))
                .andExpect(jsonPath("$.questions[0].versionNumber").value(1))
                .andExpect(jsonPath("$.questions[0].currentVersionNumber").value(2))
                .andExpect(jsonPath("$.questions[0].currentQuestionVersionId").value(second))
                .andExpect(jsonPath("$.questions[0].newerVersionAvailable").value(true));
        replaceQuestions(id, 1, question(gc, null, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].questionVersionId").value(first));
        replaceQuestions(id, 2, question(gc, second, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].versionNumber").value(2))
                .andExpect(jsonPath("$.questions[0].newerVersionAvailable").value(false));
        // The first version is neither in the template any more nor current
        replaceQuestions(id, 3, question(gc, first, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("questions[0].questionVersionId")));
    }

    @Test
    void keepsAQuestionThatWasArchivedOrMovedAfterItWasSelected() throws Exception {
        Long id = createTemplate("Screening");
        replaceQuestions(id, 0, question(gc, null, null), question(threads, null, null)).andExpect(status().isOk());
        data.setQuestionStatus(gc, "ARCHIVED");
        data.moveQuestion(threads, security);

        replaceQuestions(id, 1, question(threads, null, 10), question(gc, null, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].competency.name").value("Security"))
                .andExpect(jsonPath("$.questions[0].competencyInTemplate").value(false))
                .andExpect(jsonPath("$.questions[1].status").value("ARCHIVED"))
                .andExpect(jsonPath("$.activationIssues").value(hasItem(
                        "the question Virtual threads belongs to a competency that is not in the template")));
    }

    @Test
    void acceptsUpTo50Questions() throws Exception {
        Long id = createTemplate("Screening");
        String[] items = new String[51];
        for (int index = 0; index < items.length; index++) {
            items[index] = question(data.question("Question " + index, java, "ACTIVE"), null, null);
        }

        replaceQuestions(id, 0, items)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("questions")));
        replaceQuestions(id, 0, Arrays.copyOf(items, 50))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions.length()").value(50));
    }

    // Status

    @Test
    void activatesOnlyACompleteTemplateWithAnActiveRole() throws Exception {
        Long id = createTemplate("Screening");
        replaceQuestions(id, 0, question(gc, null, null)).andExpect(status().isOk());
        data.deactivateRole(role);

        changeStatus(id, "ACTIVE", 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The template cannot be activated: "
                        + "the engineering role Senior Java Developer is inactive; "
                        + "the competency weights total 80 instead of 100; "
                        + "the competency Spring Framework has no questions."));
        assertThat(repository.findById(id)).get().returns(TemplateStatus.DRAFT, InterviewTemplate::getStatus);
    }

    @Test
    void activatesACompleteTemplate() throws Exception {
        Long id = readyTemplate("Screening");

        changeStatus(id, "ACTIVE", 2)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.version").value(3))
                .andExpect(jsonPath("$.activationIssues").value(empty()));
    }

    @Test
    void anArchivedQuestionDoesNotPreventActivation() throws Exception {
        Long id = readyTemplate("Screening");
        data.setQuestionStatus(gc, "ARCHIVED");

        changeStatus(id, "ACTIVE", 2).andExpect(status().isOk());
    }

    @Test
    void anActiveTemplateMustStayComplete() throws Exception {
        Long id = readyTemplate("Screening");
        changeStatus(id, "ACTIVE", 2).andExpect(status().isOk());

        replaceQuestions(id, 3, question(gc, null, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("questions"))
                .andExpect(jsonPath("$.errors[0].message").value(
                        "an active template must stay complete: the competency Spring Framework has no questions"));
        replaceCompetencies(id, 3, competency(java, 50, true, 3), competency(spring, 40, false, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("competencies"));
        replaceQuestions(id, 3, question(gc, null, null), question(threads, null, null),
                question(transactions, null, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void followsTheStatusLifecycle() throws Exception {
        Long id = readyTemplate("Screening");

        changeStatus(id, "DRAFT", 2)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2));
        changeStatus(id, "ACTIVE", 2).andExpect(status().isOk());
        changeStatus(id, "DRAFT", 3)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A template cannot change from ACTIVE to DRAFT."));
        changeStatus(id, "ARCHIVED", 3).andExpect(status().isOk());
    }

    // List

    @Test
    void listsAndFiltersTemplates() throws Exception {
        Long lead = data.seniorityLevel("LEAD");
        Long architect = data.role("Software Architect", lead, true);
        Long screening = readyTemplate("Screening");
        changeStatus(screening, "ACTIVE", 2).andExpect(status().isOk());
        createTemplate("Senior interview");
        mockMvc.perform(asAdmin(json(post(PATH), createBody("Architecture interview", architect))))
                .andExpect(status().isCreated());
        Long empty = data.seniorityLevel("JUNIOR");

        list("").andExpect(jsonPath("$.content[*].name")
                        .value(contains("Architecture interview", "Screening", "Senior interview")))
                .andExpect(jsonPath("$.content[1].engineeringRole.name").value("Senior Java Developer"))
                .andExpect(jsonPath("$.content[1].seniorityLevel.code").value("SENIOR"))
                .andExpect(jsonPath("$.content[1].competencyCount").value(2))
                .andExpect(jsonPath("$.content[1].questionCount").value(2))
                .andExpect(jsonPath("$.content[1].questions").doesNotExist());
        list("engineeringRoleId=" + architect)
                .andExpect(jsonPath("$.content[*].name").value(contains("Architecture interview")));
        list("seniorityLevelId=" + senior)
                .andExpect(jsonPath("$.content[*].name").value(contains("Screening", "Senior interview")));
        list("seniorityLevelId=" + empty).andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0));
        list("status=ACTIVE").andExpect(jsonPath("$.content[*].name").value(contains("Screening")));
        list("search=INTERVIEW")
                .andExpect(jsonPath("$.content[*].name").value(contains("Architecture interview", "Senior interview")));
        list("sort=durationMinutes&direction=DESC&size=1")
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.totalPages").value(3));
    }

    @ParameterizedTest
    @CsvSource({"status, BOGUS", "engineeringRoleId, abc", "seniorityLevelId, abc", "sort, version"})
    void rejectsInvalidQueryParameters(String parameter, String value) throws Exception {
        mockMvc.perform(asAdmin(get(PATH).param(parameter, value)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void rejectsAStatusOutsideTheLifecycle() throws Exception {
        Long id = createTemplate("Screening");
        mockMvc.perform(asAdmin(json(patch(PATH + "/" + id + "/status"), "{\"status\": \"DONE\", \"version\": 0}")))
                .andExpect(status().isBadRequest());
        assertThat(repository.findById(id)).get().returns(TemplateStatus.DRAFT, InterviewTemplate::getStatus);
    }

    // Helpers

    private Long createTemplate(String name) throws Exception {
        String response = mockMvc.perform(asAdmin(json(post(PATH), createBody(name, role))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    /** A draft that can be activated: Java 60 (mandatory, minimum 3), Spring 40, two questions. Its version is 2. */
    private Long readyTemplate(String name) throws Exception {
        Long id = createTemplate(name);
        replaceCompetencies(id, 0, competency(java, 60, true, 3), competency(spring, 40, false, null))
                .andExpect(status().isOk());
        replaceQuestions(id, 1, question(gc, null, null), question(transactions, null, null))
                .andExpect(status().isOk());
        return id;
    }

    private ResultActions list(String query) throws Exception {
        return mockMvc.perform(asAdmin(get(PATH + "?" + query))).andExpect(status().isOk());
    }

    private ResultActions replaceCompetencies(Long id, long version, String... items) throws Exception {
        String body = "{\"version\": %d, \"competencies\": [%s]}".formatted(version, String.join(", ", items));
        return mockMvc.perform(asAdmin(json(put(PATH + "/" + id + "/competencies"), body)));
    }

    private ResultActions replaceQuestions(Long id, long version, String... items) throws Exception {
        String body = "{\"version\": %d, \"questions\": [%s]}".formatted(version, String.join(", ", items));
        return mockMvc.perform(asAdmin(json(put(PATH + "/" + id + "/questions"), body)));
    }

    private ResultActions changeStatus(Long id, String status, long version) throws Exception {
        return mockMvc.perform(asAdmin(json(patch(PATH + "/" + id + "/status"),
                "{\"status\": \"%s\", \"version\": %d}".formatted(status, version))));
    }

    private static String competency(Long competency, int weight, boolean mandatory, Integer minimumScore) {
        return "{\"competencyId\": %d, \"weight\": %d, \"mandatory\": %s%s}".formatted(competency, weight, mandatory,
                minimumScore == null ? "" : ", \"minimumScore\": " + minimumScore);
    }

    private static String question(Long question, Long version, Integer minutes) {
        return "{\"questionId\": %d%s%s}".formatted(question,
                version == null ? "" : ", \"questionVersionId\": " + version,
                minutes == null ? "" : ", \"allocatedDurationMinutes\": " + minutes);
    }

    private static String createBody(String name, Long role) {
        return "{\"name\": \"%s\", \"engineeringRoleId\": %d}".formatted(name, role);
    }

    private static String updateBody(String name, Long role, int duration, long version) {
        return "{\"name\": \"%s\", \"engineeringRoleId\": %d, \"durationMinutes\": %d, \"version\": %d}"
                .formatted(name, role, duration, version);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
        return request.with(csrf()).with(user(admin).roles("TECHNICAL_ADMIN"));
    }
}
