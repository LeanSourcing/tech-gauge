package com.lean.techgauge.engineeringrole;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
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
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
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
class EngineeringRoleApiTests {

    private static final String PATH = "/api/v1/engineering-roles";
    private static final String UNKNOWN_ITEM_PATH = PATH + "/" + new UUID(0, 1);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EngineeringRoleRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private RoleTestData data;
    private UUID senior;

    @BeforeEach
    void setUp() {
        data = new RoleTestData(jdbcTemplate);
        senior = data.seniorityLevel("SENIOR", true);
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    // Authentication and authorization

    static Stream<MockHttpServletRequestBuilder> writes() {
        UUID level = new UUID(0, 2);
        return Stream.of(
                json(post(PATH), createBody("Senior Java Developer", level, 90)),
                json(put(UNKNOWN_ITEM_PATH), updateBody("Senior Java Developer", level, 90, 0)),
                json(patch(UNKNOWN_ITEM_PATH + "/status"), "{\"active\": true, \"version\": 0}"),
                json(put(UNKNOWN_ITEM_PATH + "/competencies"), "{\"competencies\": [], \"version\": 0}"));
    }

    static Stream<MockHttpServletRequestBuilder> allRequests() {
        return Stream.concat(Stream.of(get(PATH), get(UNKNOWN_ITEM_PATH)), writes());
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
    void onlyTechnicalAdminsCanWrite(String role) throws Exception {
        for (MockHttpServletRequestBuilder request : writes().toList()) {
            mockMvc.perform(request.with(csrf()).with(user("test").roles(role))).andExpect(status().isForbidden());
        }
        assertThat(repository.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"HR", "INTERVIEWER", "HIRING_MANAGER", "TECHNICAL_ADMIN"})
    void everyApplicationRoleCanReadRolesWithTheirCompetencies(String role) throws Exception {
        UUID java = data.competency("Java and JVM", true);
        UUID id = createRole("Senior Java Developer");
        replace(id, 0, item(java, 100, true, 3, 4)).andExpect(status().isOk());

        mockMvc.perform(get(PATH).with(user("test").roles(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Senior Java Developer"))
                .andExpect(jsonPath("$.content[0].competencies").doesNotExist());
        mockMvc.perform(get(PATH + "/" + id).with(user("test").roles(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.competencies[0].competency.name").value("Java and JVM"))
                .andExpect(jsonPath("$.competencies[0].competency.evaluationCriteria").doesNotExist());
    }

    @Test
    void writesRequireACsrfToken() throws Exception {
        mockMvc.perform(json(post(PATH), createBody("Senior Java Developer", senior, 90))
                        .with(user("test").roles("TECHNICAL_ADMIN")))
                .andExpect(status().isForbidden());
        assertThat(repository.count()).isZero();
    }

    // Create and update

    @Test
    void createsAnInactiveRoleWithoutCompetencies() throws Exception {
        String location = mockMvc.perform(asAdmin(json(post(PATH), createBody(" Senior Java Developer ", senior, 90))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.active").value(false))
                .andReturn().getResponse().getHeader("Location");

        mockMvc.perform(asAdmin(get(location)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Senior Java Developer"))
                .andExpect(jsonPath("$.seniorityLevel.id").value(senior.toString()))
                .andExpect(jsonPath("$.seniorityLevel.code").value("SENIOR"))
                .andExpect(jsonPath("$.seniorityLevel.active").value(true))
                .andExpect(jsonPath("$.defaultDurationMinutes").value(90))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.totalWeight").value(0))
                .andExpect(jsonPath("$.competencies").isEmpty());
    }

    @Test
    void reportsEveryInvalidField() throws Exception {
        mockMvc.perform(asAdmin(json(post(PATH), """
                        {"name": " ", "defaultDurationMinutes": 14}
                        """)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field")
                        .value(contains("defaultDurationMinutes", "name", "seniorityLevelId")));
        mockMvc.perform(asAdmin(json(post(PATH), createBody("Role", senior, 481))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("defaultDurationMinutes")));
    }

    @Test
    void requiresAnExistingActiveSeniorityLevel() throws Exception {
        UUID inactive = data.seniorityLevel("LEGACY", false);

        for (UUID level : List.of(inactive, new UUID(0, 9))) {
            mockMvc.perform(asAdmin(json(post(PATH), createBody("Role", level, 60))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[*].field").value(contains("seniorityLevelId")));
        }
        assertThat(repository.count()).isZero();
    }

    @Test
    void keepsADeactivatedSeniorityLevelButDoesNotAllowSelectingOne() throws Exception {
        UUID id = createRole("Senior Java Developer");
        data.deactivateSeniorityLevel(senior);
        UUID legacy = data.seniorityLevel("LEGACY", false);

        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), updateBody("Senior Java Engineer", senior, 120, 0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Senior Java Engineer"))
                .andExpect(jsonPath("$.description").doesNotExist())
                .andExpect(jsonPath("$.defaultDurationMinutes").value(120))
                .andExpect(jsonPath("$.seniorityLevel.active").value(false))
                .andExpect(jsonPath("$.version").value(1));
        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), updateBody("Senior Java Engineer", legacy, 120, 1))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("seniorityLevelId")));
    }

    @Test
    void rejectsUpdatesBasedOnAnOutdatedVersionAndUnknownRoles() throws Exception {
        UUID id = createRole("Senior Java Developer");
        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), updateBody("Renamed", senior, 90, 0))))
                .andExpect(status().isOk());

        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), updateBody("Again", senior, 90, 0))))
                .andExpect(status().isConflict());
        mockMvc.perform(asAdmin(get(UNKNOWN_ITEM_PATH))).andExpect(status().isNotFound());
        mockMvc.perform(asAdmin(json(put(UNKNOWN_ITEM_PATH), updateBody("Role", senior, 90, 0))))
                .andExpect(status().isNotFound());
        mockMvc.perform(asAdmin(json(patch(UNKNOWN_ITEM_PATH + "/status"), "{\"active\": true, \"version\": 0}")))
                .andExpect(status().isNotFound());
        replace(new UUID(0, 1), 0).andExpect(status().isNotFound());
    }

    // Competency set

    @Test
    void replacesTheCompetencySetInTheRequestedOrder() throws Exception {
        UUID java = data.competency("Java and JVM", true);
        UUID spring = data.competency("Spring Framework", true);
        UUID id = createRole("Senior Java Developer");

        replace(id, 0, item(spring, 60, true, 3, 4), item(java, 40, false, null, 3))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.totalWeight").value(100))
                .andExpect(jsonPath("$.competencies[*].competency.name").value(contains("Spring Framework", "Java and JVM")))
                .andExpect(jsonPath("$.competencies[0].weight").value(60))
                .andExpect(jsonPath("$.competencies[0].mandatory").value(true))
                .andExpect(jsonPath("$.competencies[0].minimumScore").value(3))
                .andExpect(jsonPath("$.competencies[0].expectedScore").value(4))
                .andExpect(jsonPath("$.competencies[1].minimumScore").doesNotExist());

        replace(id, 1, item(java, 30, true, 2, 2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.competencies[*].competency.name").value(contains("Java and JVM")));
        mockMvc.perform(asAdmin(get(PATH + "/" + id)))
                .andExpect(jsonPath("$.totalWeight").value(30))
                .andExpect(jsonPath("$.competencies[0].weight").value(30));
    }

    @Test
    void incrementsTheVersionEvenWhenOnlyAWeightChanges() throws Exception {
        UUID java = data.competency("Java and JVM", true);
        UUID id = createRole("Senior Java Developer");
        replace(id, 0, item(java, 50, false, null, null)).andExpect(jsonPath("$.version").value(1));

        replace(id, 1, item(java, 60, false, null, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2));
    }

    @Test
    void rejectsASecondReplacementBasedOnTheSameVersion() throws Exception {
        UUID java = data.competency("Java and JVM", true);
        UUID spring = data.competency("Spring Framework", true);
        UUID id = createRole("Senior Java Developer");

        replace(id, 0, item(java, 50, false, null, null)).andExpect(status().isOk());
        replace(id, 0, item(spring, 50, false, null, null)).andExpect(status().isConflict());
        mockMvc.perform(asAdmin(get(PATH + "/" + id)))
                .andExpect(jsonPath("$.competencies[*].competency.name").value(contains("Java and JVM")));
    }

    @Test
    void reportsEveryInvalidCompetency() throws Exception {
        UUID java = data.competency("Java and JVM", true);
        UUID inactive = data.competency("Struts", false);
        UUID id = createRole("Senior Java Developer");

        replace(id, 0,
                item(java, 30, false, 3, null),
                item(java, 10, true, null, null),
                item(inactive, 10, true, 4, 3),
                item(new UUID(0, 7), 60, false, null, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains(
                        "competencies[0].minimumScore",
                        "competencies[1].competencyId",
                        "competencies[2].competencyId",
                        "competencies[2].expectedScore",
                        "competencies[3].competencyId",
                        "competencies")))
                .andExpect(jsonPath("$.errors[5].message").value("weights must not total more than 100; they total 110"));
        mockMvc.perform(asAdmin(get(PATH + "/" + id))).andExpect(jsonPath("$.version").value(0));
    }

    @Test
    void reportsCompetencyErrorsInListOrder() throws Exception {
        UUID id = createRole("Senior Java Developer");
        String[] items = new String[12];
        for (int index = 0; index < items.length; index++) {
            UUID competency = data.competency("Competency " + (char) ('a' + index), true);
            boolean invalid = index == 2 || index == 10;
            items[index] = item(competency, 1, false, invalid ? 3 : null, null);
        }

        replace(id, 0, items)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field")
                        .value(contains("competencies[2].minimumScore", "competencies[10].minimumScore")));
    }

    @Test
    void rejectsAReplacementBasedOnAVersionUsedByAStatusChange() throws Exception {
        UUID java = data.competency("Java and JVM", true);
        UUID id = createRole("Senior Java Developer");
        replace(id, 0, item(java, 100, false, null, null)).andExpect(status().isOk());

        changeStatus(id, true, 1).andExpect(status().isOk());
        replace(id, 1, item(java, 100, true, 3, null)).andExpect(status().isConflict());
        mockMvc.perform(asAdmin(get(PATH + "/" + id)))
                .andExpect(jsonPath("$.competencies[0].mandatory").value(false));
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {
            "0,   NULL, NULL, competencies[0].weight",
            "101, NULL, NULL, competencies[0].weight",
            "50,  0,    NULL, competencies[0].minimumScore",
            "50,  NULL, 6,    competencies[0].expectedScore"
    })
    void rejectsValuesOutsideTheirRanges(int weight, Integer minimumScore, Integer expectedScore, String field)
            throws Exception {
        UUID java = data.competency("Java and JVM", true);
        UUID id = createRole("Senior Java Developer");

        replace(id, 0, item(java, weight, true, minimumScore, expectedScore))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains(field)));
    }

    @Test
    void keepsACompetencyThatWasDeactivatedAfterItWasSelected() throws Exception {
        UUID java = data.competency("Java and JVM", true);
        UUID id = createRole("Senior Java Developer");
        replace(id, 0, item(java, 40, true, 3, null)).andExpect(status().isOk());
        data.deactivateCompetency(java);

        replace(id, 1, item(java, 50, true, 3, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.competencies[0].competency.active").value(false));
    }

    // Status

    @Test
    void activatesARoleOnlyWhenItsWeightsTotal100() throws Exception {
        UUID java = data.competency("Java and JVM", true);
        UUID spring = data.competency("Spring Framework", true);
        UUID id = createRole("Senior Java Developer");
        replace(id, 0, item(java, 70, true, 3, null)).andExpect(status().isOk());

        changeStatus(id, true, 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail")
                        .value("A role can be activated only when its competency weights total 100; they total 70."));

        replace(id, 1, item(java, 70, true, 3, null), item(spring, 30, false, null, null)).andExpect(status().isOk());
        changeStatus(id, true, 2)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.version").value(3));
    }

    @Test
    void activatesARoleThatStillUsesDeactivatedReferences() throws Exception {
        UUID java = data.competency("Java and JVM", true);
        UUID id = createRole("Senior Java Developer");
        replace(id, 0, item(java, 100, true, 3, null)).andExpect(status().isOk());
        data.deactivateCompetency(java);
        data.deactivateSeniorityLevel(senior);

        changeStatus(id, true, 1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.seniorityLevel.active").value(false))
                .andExpect(jsonPath("$.competencies[0].competency.active").value(false));
    }

    @Test
    void keepsTheWeightsOfAnActiveRoleAt100() throws Exception {
        UUID java = data.competency("Java and JVM", true);
        UUID id = activeRole("Senior Java Developer", java);

        replace(id, 2, item(java, 90, true, null, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("weights must total 100 for an active role; they total 90"));
        replace(id, 2).andExpect(status().isBadRequest());

        changeStatus(id, false, 2).andExpect(status().isOk());
        replace(id, 3).andExpect(status().isOk()).andExpect(jsonPath("$.totalWeight").value(0));
    }

    @Test
    void namesAreUniqueAmongActiveRolesIgnoringCase() throws Exception {
        UUID java = data.competency("Java and JVM", true);
        activeRole("Senior Java Developer", java);
        UUID second = createRole("SENIOR java developer");
        replace(second, 0, item(java, 100, false, null, null)).andExpect(status().isOk());

        changeStatus(second, true, 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail")
                        .value("An active engineering role named SENIOR java developer already exists."));

        UUID third = activeRole("Technical Lead", java);
        mockMvc.perform(asAdmin(json(put(PATH + "/" + third), updateBody("senior JAVA developer", senior, 90, 2))))
                .andExpect(status().isConflict());
    }

    // List

    @Test
    void listsAndFiltersRoles() throws Exception {
        UUID lead = data.seniorityLevel("LEAD", true);
        UUID java = data.competency("Java and JVM", true);
        createRole("Senior Java Developer");
        activeRole("Software Architect", java);
        UUID techLead = createRole("Technical Lead");
        mockMvc.perform(asAdmin(json(put(PATH + "/" + techLead), updateBody("Technical Lead", lead, 60, 0))))
                .andExpect(status().isOk());

        mockMvc.perform(asAdmin(get(PATH).param("size", "2")))
                .andExpect(jsonPath("$.content[*].name").value(contains("Senior Java Developer", "Software Architect")))
                .andExpect(jsonPath("$.content[0].seniorityLevel.code").value("SENIOR"))
                .andExpect(jsonPath("$.totalElements").value(3));
        mockMvc.perform(asAdmin(get(PATH).param("active", "true")))
                .andExpect(jsonPath("$.content[*].name").value(contains("Software Architect")));
        mockMvc.perform(asAdmin(get(PATH).param("seniorityLevelId", lead.toString())))
                .andExpect(jsonPath("$.content[*].name").value(contains("Technical Lead")));
        mockMvc.perform(asAdmin(get(PATH).param("search", "java")))
                .andExpect(jsonPath("$.content[*].name").value(contains("Senior Java Developer")));
        mockMvc.perform(asAdmin(get(PATH).param("sort", "defaultDurationMinutes")))
                .andExpect(jsonPath("$.content[0].name").value("Technical Lead"));
    }

    @ParameterizedTest
    @CsvSource({"seniorityLevelId, not-a-uuid", "active, maybe", "sort, totalWeight", "size, 0"})
    void rejectsInvalidQueryParameters(String parameter, String value) throws Exception {
        mockMvc.perform(asAdmin(get(PATH).param(parameter, value)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains(parameter)));
    }

    // Helpers

    private UUID createRole(String name) throws Exception {
        String response = mockMvc.perform(asAdmin(json(post(PATH), createBody(name, senior, 90))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(response, "$.id"));
    }

    /** Creates a role with one competency weighted 100 and activates it; the resulting version is 2. */
    private UUID activeRole(String name, UUID competency) throws Exception {
        UUID id = createRole(name);
        replace(id, 0, item(competency, 100, true, 3, null)).andExpect(status().isOk());
        changeStatus(id, true, 1).andExpect(status().isOk());
        return id;
    }

    private ResultActions replace(UUID id, long version, String... items) throws Exception {
        String body = "{\"version\": %d, \"competencies\": [%s]}".formatted(version, String.join(", ", items));
        return mockMvc.perform(asAdmin(json(put(PATH + "/" + id + "/competencies"), body)));
    }

    private ResultActions changeStatus(UUID id, boolean active, long version) throws Exception {
        return mockMvc.perform(asAdmin(json(patch(PATH + "/" + id + "/status"),
                "{\"active\": %s, \"version\": %d}".formatted(active, version))));
    }

    private static String item(UUID competency, int weight, boolean mandatory, Integer minimum, Integer expected) {
        return Arrays.stream(new String[] {
                        "\"competencyId\": \"" + competency + "\"",
                        "\"weight\": " + weight,
                        "\"mandatory\": " + mandatory,
                        minimum == null ? null : "\"minimumScore\": " + minimum,
                        expected == null ? null : "\"expectedScore\": " + expected})
                .filter(part -> part != null)
                .collect(Collectors.joining(", ", "{", "}"));
    }

    private static String createBody(String name, UUID seniorityLevel, int duration) {
        return """
                {"name": "%s", "seniorityLevelId": "%s", "defaultDurationMinutes": %d}
                """.formatted(name, seniorityLevel, duration);
    }

    private static String updateBody(String name, UUID seniorityLevel, int duration, long version) {
        return """
                {"name": "%s", "seniorityLevelId": "%s", "defaultDurationMinutes": %d, "version": %d}
                """.formatted(name, seniorityLevel, duration, version);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
        return request.with(csrf()).with(user("admin").roles("TECHNICAL_ADMIN"));
    }
}
