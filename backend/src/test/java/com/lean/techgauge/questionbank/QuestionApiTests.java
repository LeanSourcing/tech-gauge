package com.lean.techgauge.questionbank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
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
import com.lean.techgauge.common.TestActors;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class QuestionApiTests {

    private static final String PATH = "/api/v1/questions";
    private static final String UNKNOWN_ITEM_PATH = PATH + "/" + Long.valueOf(Long.MAX_VALUE - 1);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private QuestionRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private QuestionTestData data;
    private Long mid;
    private Long senior;
    private Long java;

    @BeforeEach
    void setUp() {
        actors = new TestActors(jdbcTemplate);
        admin = actors.technicalAdministrator();
        data = new QuestionTestData(jdbcTemplate);
        mid = data.seniorityLevel("MID", 2, true);
        senior = data.seniorityLevel("SENIOR", 3, true);
        java = data.competency("Java and JVM", true);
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
        String versionBody = "{\"version\": 0, \"content\": " + JSON.writeValueAsString(versionContent("Text")) + "}";
        return Stream.of(
                get(PATH),
                get(UNKNOWN_ITEM_PATH),
                get(UNKNOWN_ITEM_PATH + "/versions"),
                get(UNKNOWN_ITEM_PATH + "/versions/" + Long.valueOf(Long.MAX_VALUE - 2)),
                json(post(PATH), JSON.writeValueAsString(createBody("Title", Long.valueOf(Long.MAX_VALUE - 3), List.of(Long.valueOf(Long.MAX_VALUE - 4))))),
                json(put(UNKNOWN_ITEM_PATH), JSON.writeValueAsString(
                        updateBody("Title", Long.valueOf(Long.MAX_VALUE - 3), List.of(Long.valueOf(Long.MAX_VALUE - 4)), 0))),
                json(patch(UNKNOWN_ITEM_PATH + "/status"), "{\"status\": \"ACTIVE\", \"version\": 0}"),
                json(post(UNKNOWN_ITEM_PATH + "/versions"), versionBody));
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
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        assertThat(repository.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"HR", "INTERVIEWER", "HIRING_MANAGER"})
    void onlyTechnicalAdminsCanReadOrWriteQuestions(String role) throws Exception {
        Long id = createQuestion("Garbage collection");

        List<MockHttpServletRequestBuilder> requests = new ArrayList<>(allRequests().toList());
        requests.add(get(PATH + "/" + id));
        requests.add(get(PATH + "/" + id + "/versions"));
        for (MockHttpServletRequestBuilder request : requests) {
            mockMvc.perform(request.with(csrf()).with(user("test").roles(role)))
                    .andExpect(status().isForbidden());
        }
        assertThat(repository.count()).isOne();
    }


    // Create

    @Test
    void createsADraftQuestionWithItsFirstVersion() throws Exception {
        Map<String, Object> body = createBody(" Garbage collection ", java, List.of(senior, mid));
        body.put("tags", List.of("JVM", "memory-model", "jvm"));
        Map<String, Object> content = versionContent(" How does G1 work? ");
        content.put("practicalScenario", "  ");
        content.put("followUpQuestions", List.of(" What about ZGC? ", "When would you tune regions?"));
        body.put("content", content);

        String location = mockMvc.perform(asAdmin(json(post(PATH), JSON.writeValueAsString(body))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn().getResponse().getHeader("Location");

        mockMvc.perform(asAdmin(get(location)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Garbage collection"))
                .andExpect(jsonPath("$.competency.name").value("Java and JVM"))
                .andExpect(jsonPath("$.competency.evaluationCriteria").doesNotExist())
                .andExpect(jsonPath("$.type").value("THEORETICAL"))
                .andExpect(jsonPath("$.difficulty").value("ADVANCED"))
                .andExpect(jsonPath("$.estimatedDurationMinutes").value(15))
                .andExpect(jsonPath("$.seniorityLevels[*].code").value(contains("MID", "SENIOR")))
                .andExpect(jsonPath("$.tags").value(contains("jvm", "memory-model")))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.currentVersionNumber").value(1))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.currentVersion.versionNumber").value(1))
                .andExpect(jsonPath("$.currentVersion.questionText").value("How does G1 work?"))
                .andExpect(jsonPath("$.currentVersion.expectedAnswer").value("Regions and concurrent marking."))
                .andExpect(jsonPath("$.currentVersion.rubric.score1").value("No idea."))
                .andExpect(jsonPath("$.currentVersion.rubric.score5").value("Explains trade-offs."))
                .andExpect(jsonPath("$.currentVersion.practicalScenario").doesNotExist())
                .andExpect(jsonPath("$.currentVersion.followUpQuestions")
                        .value(contains("What about ZGC?", "When would you tune regions?")));
    }

    @Test
    void reportsEveryInvalidField() throws Exception {
        Map<String, Object> rubric = rubric();
        rubric.remove("score3");
        rubric.put("score4", " ");
        mockMvc.perform(asAdmin(json(post(PATH), JSON.writeValueAsString(Map.of(
                        "title", " ",
                        "estimatedDurationMinutes", 121,
                        "seniorityLevelIds", List.of(),
                        "tags", List.of("java memory", "ok", " padded"),
                        "content", Map.of("questionText", "Text", "rubric", rubric,
                                "followUpQuestions", List.of("Fine", " ")))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(containsInAnyOrder(
                        "competencyId", "content.expectedAnswer", "content.followUpQuestions[1]",
                        "content.rubric.score3", "content.rubric.score4", "difficulty", "estimatedDurationMinutes",
                        "seniorityLevelIds", "tags[0]", "tags[2]", "title", "type")));
    }

    @Test
    void limitsTheLengthOfATag() throws Exception {
        Map<String, Object> body = createBody("Title", java, List.of(senior));
        body.put("tags", List.of("a".repeat(50), "b".repeat(51)));

        mockMvc.perform(asAdmin(json(post(PATH), JSON.writeValueAsString(body))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("tags[1]")));
    }

    @Test
    void limitsTheNumberOfTagsAndFollowUpQuestions() throws Exception {
        Map<String, Object> body = createBody("Title", java, List.of(senior));
        body.put("tags", List.of("t1", "t2", "t3", "t4", "t5", "t6", "t7", "t8", "t9", "t10", "t11"));
        Map<String, Object> content = versionContent("Text");
        content.put("followUpQuestions", List.of("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11"));
        body.put("content", content);

        mockMvc.perform(asAdmin(json(post(PATH), JSON.writeValueAsString(body))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("content.followUpQuestions", "tags")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"SOMETHING", "theoretical"})
    void rejectsUnknownEnumValues(String type) throws Exception {
        Map<String, Object> body = createBody("Title", java, List.of(senior));
        body.put("type", type);

        mockMvc.perform(asAdmin(json(post(PATH), JSON.writeValueAsString(body))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("type")));
    }

    @Test
    void reportsEveryInvalidReference() throws Exception {
        Long inactiveLevel = data.seniorityLevel("LEGACY", 9, false);
        Long inactiveCompetency = data.competency("Struts", false);

        for (Long competency : List.of(inactiveCompetency, Long.valueOf(Long.MAX_VALUE - 5))) {
            mockMvc.perform(asAdmin(json(post(PATH), JSON.writeValueAsString(
                            createBody("Title", competency, List.of(senior, senior, inactiveLevel, Long.valueOf(Long.MAX_VALUE - 6)))))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[*].field").value(contains("competencyId",
                            "seniorityLevelIds[1]", "seniorityLevelIds[2]", "seniorityLevelIds[3]")));
        }
        assertThat(repository.count()).isZero();
    }

    // Update

    @Test
    void updatesMetadataWithoutCreatingAContentVersion() throws Exception {
        Long spring = data.competency("Spring Framework", true);
        Long id = createQuestion("Garbage collection");
        Map<String, Object> body = updateBody("Bean scopes", spring, List.of(mid), 0);
        body.put("type", "CODING");
        body.put("difficulty", "EXPERT");
        body.put("estimatedDurationMinutes", 30);

        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), JSON.writeValueAsString(body))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Bean scopes"))
                .andExpect(jsonPath("$.competency.name").value("Spring Framework"))
                .andExpect(jsonPath("$.type").value("CODING"))
                .andExpect(jsonPath("$.difficulty").value("EXPERT"))
                .andExpect(jsonPath("$.estimatedDurationMinutes").value(30))
                .andExpect(jsonPath("$.seniorityLevels[*].code").value(contains("MID")))
                .andExpect(jsonPath("$.tags").isEmpty())
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.currentVersionNumber").value(1))
                .andExpect(jsonPath("$.currentVersion.questionText").value("Question text"));
    }

    @Test
    void anUpdateWithoutChangesKeepsTheVersion() throws Exception {
        Map<String, Object> body = updateBody("Garbage collection", java, List.of(senior, mid), 0);
        body.put("tags", List.of("jvm", "gc"));
        Map<String, Object> create = new LinkedHashMap<>(body);
        create.remove("version");
        create.put("content", versionContent("Question text"));
        String response = mockMvc.perform(asAdmin(json(post(PATH), JSON.writeValueAsString(create))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number id = JsonPath.read(response, "$.id");
        String updatedAt = JsonPath.read(mockMvc.perform(asAdmin(get(PATH + "/" + id)))
                .andReturn().getResponse().getContentAsString(), "$.updatedAt");

        // The same values in another order and case
        body.put("seniorityLevelIds", List.of(mid, senior));
        body.put("tags", List.of("GC", "jvm"));
        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), JSON.writeValueAsString(body))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.updatedAt").value(updatedAt));
    }

    @Test
    void keepsDeactivatedReferencesButDoesNotAllowSelectingThem() throws Exception {
        Long id = createQuestion("Garbage collection");
        data.deactivateCompetency(java);
        data.deactivateSeniorityLevel(senior);
        Long legacy = data.seniorityLevel("LEGACY", 9, false);

        mockMvc.perform(asAdmin(json(put(PATH + "/" + id),
                        JSON.writeValueAsString(updateBody("Renamed", java, List.of(senior), 0)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.competency.active").value(false))
                .andExpect(jsonPath("$.seniorityLevels[0].active").value(false));
        mockMvc.perform(asAdmin(json(put(PATH + "/" + id),
                        JSON.writeValueAsString(updateBody("Renamed", java, List.of(senior, legacy), 1)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("seniorityLevelIds[1]")));
        changeStatus(id, "ACTIVE", 1).andExpect(status().isOk());
    }

    @Test
    void rejectsChangesBasedOnAnOutdatedVersion() throws Exception {
        Long id = createQuestion("Garbage collection");
        changeStatus(id, "ACTIVE", 0).andExpect(status().isOk());

        mockMvc.perform(asAdmin(json(put(PATH + "/" + id),
                        JSON.writeValueAsString(updateBody("Title", java, List.of(senior), 0)))))
                .andExpect(status().isConflict());
        createVersion(id, 0, versionContent("New text")).andExpect(status().isConflict());
        changeStatus(id, "ARCHIVED", 0).andExpect(status().isConflict());
    }

    @Test
    void returnsNotFoundForUnknownQuestionsAndVersions() throws Exception {
        Long id = createQuestion("Garbage collection");
        Long other = createQuestion("Class loading");
        Number versionOfOther = JsonPath.read(mockMvc.perform(asAdmin(get(PATH + "/" + other)))
                .andReturn().getResponse().getContentAsString(), "$.currentVersion.id");

        mockMvc.perform(asAdmin(get(UNKNOWN_ITEM_PATH))).andExpect(status().isNotFound());
        mockMvc.perform(asAdmin(get(UNKNOWN_ITEM_PATH + "/versions"))).andExpect(status().isNotFound());
        mockMvc.perform(asAdmin(get(PATH + "/" + id + "/versions/" + versionOfOther)))
                .andExpect(status().isNotFound());
        createVersion(Long.valueOf(Long.MAX_VALUE - 1), 0, versionContent("Text")).andExpect(status().isNotFound());
        changeStatus(Long.valueOf(Long.MAX_VALUE - 1), "ACTIVE", 0).andExpect(status().isNotFound());
    }

    // Versions

    @Test
    void addsContentVersionsAndKeepsTheHistory() throws Exception {
        Long id = createQuestion("Garbage collection");
        Map<String, Object> second = versionContent("How does ZGC work?");
        second.put("practicalScenario", "A service with 64 GB heap.");

        String location = createVersion(id, 0, second)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.currentVersionNumber").value(2))
                .andExpect(jsonPath("$.currentVersion.versionNumber").value(2))
                .andExpect(jsonPath("$.currentVersion.questionText").value("How does ZGC work?"))
                .andExpect(jsonPath("$.currentVersion.practicalScenario").value("A service with 64 GB heap."))
                .andReturn().getResponse().getHeader("Location");
        assertThat(location).startsWith(PATH + "/" + id + "/versions/");
        createVersion(id, 1, versionContent("Third")).andExpect(status().isCreated());

        String history = mockMvc.perform(asAdmin(get(PATH + "/" + id + "/versions")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].versionNumber").value(contains(1, 2, 3)))
                .andExpect(jsonPath("$.content[0].questionText").doesNotExist())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andReturn().getResponse().getContentAsString();
        mockMvc.perform(asAdmin(get(PATH + "/" + id + "/versions").param("direction", "DESC")))
                .andExpect(jsonPath("$.content[*].versionNumber").value(contains(3, 2, 1)));

        Number firstId = JsonPath.read(history, "$.content[0].id");
        mockMvc.perform(asAdmin(get(PATH + "/" + id + "/versions/" + firstId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versionNumber").value(1))
                .andExpect(jsonPath("$.questionText").value("Question text"))
                .andExpect(jsonPath("$.rubric.score3").value("Knows the basics."));
        mockMvc.perform(asAdmin(get(location)))
                .andExpect(jsonPath("$.versionNumber").value(2));
    }

    @Test
    void validatesTheContentOfANewVersion() throws Exception {
        Long id = createQuestion("Garbage collection");
        Map<String, Object> content = versionContent("Text");
        content.put("rubric", Map.of("score1", "Only one level"));

        createVersion(id, 0, content)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains(
                        "content.rubric.score2", "content.rubric.score3", "content.rubric.score4",
                        "content.rubric.score5")));
        mockMvc.perform(asAdmin(get(PATH + "/" + id))).andExpect(jsonPath("$.currentVersionNumber").value(1));
    }

    // Status

    @Test
    void followsTheStatusWorkflow() throws Exception {
        Long id = createQuestion("Garbage collection");

        changeStatus(id, "ACTIVE", 0).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        changeStatus(id, "ACTIVE", 1).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        changeStatus(id, "DRAFT", 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A question cannot change from ACTIVE to DRAFT."));
        changeStatus(id, "ARCHIVED", 1).andExpect(status().isOk());
        changeStatus(id, "ACTIVE", 2).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));

        Long draft = createQuestion("Class loading");
        changeStatus(draft, "ARCHIVED", 0).andExpect(status().isOk());
        changeStatus(draft, "DRAFT", 1).andExpect(status().isConflict());
    }

    @Test
    void archivedQuestionsAreReadOnlyUntilReactivated() throws Exception {
        Long id = createQuestion("Garbage collection");
        changeStatus(id, "ARCHIVED", 0).andExpect(status().isOk());

        mockMvc.perform(asAdmin(json(put(PATH + "/" + id),
                        JSON.writeValueAsString(updateBody("Renamed", java, List.of(senior), 1)))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("An archived question cannot be changed. Reactivate it first."));
        createVersion(id, 1, versionContent("New text")).andExpect(status().isConflict());

        changeStatus(id, "ACTIVE", 1).andExpect(status().isOk());
        createVersion(id, 2, versionContent("New text")).andExpect(status().isCreated());
    }

    // List

    @Test
    void listsAndFiltersQuestionsWithoutTheirContent() throws Exception {
        Long spring = data.competency("Spring Framework", true);
        Long gc = createQuestion("Garbage collection");
        Map<String, Object> beans = createBody("Bean scopes", spring, List.of(mid));
        beans.put("type", "CODING");
        beans.put("difficulty", "BASIC");
        beans.put("tags", List.of("spring-core"));
        mockMvc.perform(asAdmin(json(post(PATH), JSON.writeValueAsString(beans)))).andExpect(status().isCreated());
        createQuestion("Class loading");
        changeStatus(gc, "ACTIVE", 0).andExpect(status().isOk());

        mockMvc.perform(asAdmin(get(PATH).param("size", "2")))
                .andExpect(jsonPath("$.content[*].title").value(contains("Bean scopes", "Class loading")))
                .andExpect(jsonPath("$.content[0].competency.name").value("Spring Framework"))
                .andExpect(jsonPath("$.content[0].seniorityLevels[0].code").value("MID"))
                .andExpect(jsonPath("$.content[0].tags").value(contains("spring-core")))
                .andExpect(jsonPath("$.content[0].currentVersion").doesNotExist())
                .andExpect(jsonPath("$.content[0].expectedAnswer").doesNotExist())
                .andExpect(jsonPath("$.totalElements").value(3));
        expectTitles(get(PATH).param("competencyId", spring.toString()), "Bean scopes");
        expectTitles(get(PATH).param("seniorityLevelId", senior.toString()), "Class loading", "Garbage collection");
        expectTitles(get(PATH).param("type", "CODING"), "Bean scopes");
        expectTitles(get(PATH).param("difficulty", "ADVANCED"), "Class loading", "Garbage collection");
        expectTitles(get(PATH).param("status", "ACTIVE"), "Garbage collection");
        expectTitles(get(PATH).param("tag", "Spring-Core"), "Bean scopes");
        expectTitles(get(PATH).param("tag", " "), "Bean scopes", "Class loading", "Garbage collection");
        expectTitles(get(PATH).param("search", "LOAD"), "Class loading");
        expectTitles(get(PATH).param("sort", "createdAt").param("direction", "DESC"),
                "Class loading", "Bean scopes", "Garbage collection");
    }

    @ParameterizedTest
    @CsvSource({
            "competencyId, not-a-number", "seniorityLevelId, 4.2", "type, ESSAY", "difficulty, HARD",
            "status, DELETED", "sort, difficulty"
    })
    void rejectsInvalidQueryParameters(String parameter, String value) throws Exception {
        mockMvc.perform(asAdmin(get(PATH).param(parameter, value)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains(parameter)));
    }

    @Test
    void rejectsControlCharactersInTheTagFilter() throws Exception {
        for (String tag : List.of("a\u0000b", "a\u0085b", "a\uD800b")) {
            mockMvc.perform(asAdmin(get(PATH).param("tag", tag)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[*].field").value(contains("tag")));
        }
    }

    @Test
    void sortsVersionsOnlyByNumber() throws Exception {
        Long id = createQuestion("Garbage collection");

        mockMvc.perform(asAdmin(get(PATH + "/" + id + "/versions").param("sort", "createdAt")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("sort")));
    }

    // Helpers

    private void expectTitles(MockHttpServletRequestBuilder request, String... titles) throws Exception {
        mockMvc.perform(asAdmin(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].title").value(contains(titles)));
    }

    private Long createQuestion(String title) throws Exception {
        String response = mockMvc.perform(asAdmin(json(post(PATH),
                        JSON.writeValueAsString(createBody(title, java, List.of(senior))))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private ResultActions createVersion(Long id, long version, Map<String, Object> content) throws Exception {
        return mockMvc.perform(asAdmin(json(post(PATH + "/" + id + "/versions"),
                JSON.writeValueAsString(Map.of("version", version, "content", content)))));
    }

    private ResultActions changeStatus(Long id, String status, long version) throws Exception {
        return mockMvc.perform(asAdmin(json(patch(PATH + "/" + id + "/status"),
                "{\"status\": \"%s\", \"version\": %d}".formatted(status, version))));
    }

    private static Map<String, Object> createBody(String title, Long competency, List<Long> levels) {
        Map<String, Object> body = metadata(title, competency, levels);
        body.put("content", versionContent("Question text"));
        return body;
    }

    private static Map<String, Object> updateBody(String title, Long competency, List<Long> levels, long version) {
        Map<String, Object> body = metadata(title, competency, levels);
        body.put("version", version);
        return body;
    }

    private static Map<String, Object> metadata(String title, Long competency, List<Long> levels) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("competencyId", competency);
        body.put("type", "THEORETICAL");
        body.put("difficulty", "ADVANCED");
        body.put("estimatedDurationMinutes", 15);
        body.put("seniorityLevelIds", levels);
        return body;
    }

    private static Map<String, Object> versionContent(String questionText) {
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("questionText", questionText);
        content.put("expectedAnswer", "Regions and concurrent marking.");
        content.put("rubric", rubric());
        return content;
    }

    private static Map<String, Object> rubric() {
        Map<String, Object> rubric = new LinkedHashMap<>();
        rubric.put("score1", "No idea.");
        rubric.put("score2", "Vague answer.");
        rubric.put("score3", "Knows the basics.");
        rubric.put("score4", "Knows the details.");
        rubric.put("score5", "Explains trade-offs.");
        return rubric;
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
        return request.with(csrf()).with(user(admin).roles("TECHNICAL_ADMIN"));
    }
}
