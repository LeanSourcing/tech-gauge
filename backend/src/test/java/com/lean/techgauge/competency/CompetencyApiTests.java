package com.lean.techgauge.competency;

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

import com.lean.techgauge.TestcontainersConfiguration;
import com.lean.techgauge.common.TestActors;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CompetencyApiTests {

    private static final String PATH = "/api/v1/competencies";
    private static final String UNKNOWN_ITEM_PATH = PATH + "/" + Long.valueOf(Long.MAX_VALUE - 1);
    private static final String VALID_CREATE = """
            {"name": "Java and JVM", "description": "Language and runtime", "category": "BACKEND",
             "evaluationCriteria": "Explains garbage collection trade-offs"}
            """;
    private static final String VALID_UPDATE = """
            {"name": "Java Platform", "category": "BACKEND", "evaluationCriteria": "Explains the memory model",
             "version": 0}
            """;
    private static final String VALID_STATUS = """
            {"active": false, "version": 0}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CompetencyRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private TestActors actors;
    private String admin;

    @BeforeEach
    void setUpActor() {
        actors = new TestActors(jdbcTemplate);
        admin = actors.technicalAdministrator();
    }

    @AfterEach
    void cleanUp() {
        repository.deleteAll();
        actors.deleteAll();
    }

    // Authentication and authorization

    static Stream<MockHttpServletRequestBuilder> adminOnlyRequests() {
        return Stream.of(
                get(UNKNOWN_ITEM_PATH),
                json(post(PATH), VALID_CREATE),
                json(put(UNKNOWN_ITEM_PATH), VALID_UPDATE),
                json(patch(UNKNOWN_ITEM_PATH + "/status"), VALID_STATUS));
    }

    static Stream<MockHttpServletRequestBuilder> allRequests() {
        return Stream.concat(Stream.of(get(PATH)), adminOnlyRequests());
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
    void onlyTechnicalAdminsCanReadDetailsAndWrite(String role) throws Exception {
        Long id = existing("Java and JVM", CompetencyCategory.BACKEND, true);

        mockMvc.perform(get(PATH + "/" + id).with(user("test").roles(role))).andExpect(status().isForbidden());
        for (MockHttpServletRequestBuilder request : adminOnlyRequests().toList()) {
            mockMvc.perform(request.with(csrf()).with(user("test").roles(role))).andExpect(status().isForbidden());
        }
        assertThat(repository.count()).isOne();
    }

    @ParameterizedTest
    @ValueSource(strings = {"HR", "INTERVIEWER", "HIRING_MANAGER", "TECHNICAL_ADMIN"})
    void everyApplicationRoleCanListWithoutEvaluationCriteria(String role) throws Exception {
        existing("Java and JVM", CompetencyCategory.BACKEND, true);

        mockMvc.perform(get(PATH).with(user("test").roles(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Java and JVM"))
                .andExpect(jsonPath("$.content[0].category").value("BACKEND"))
                .andExpect(jsonPath("$.content[0].evaluationCriteria").doesNotExist());
    }

    @Test
    void searchMatchesOnlyNamesSoThatCriteriaCannotBeProbed() throws Exception {
        Competency competency = new Competency("Java and JVM", "Public description", CompetencyCategory.BACKEND,
                "Confidential criteria");
        repository.saveAndFlush(competency);

        for (String search : List.of("Confidential", "Public")) {
            mockMvc.perform(get(PATH).param("search", search).with(user("test").roles("INTERVIEWER")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(0));
        }
    }


    // Create

    @Test
    void createsACompetency() throws Exception {
        String location = mockMvc.perform(asAdmin(json(post(PATH), VALID_CREATE)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");

        mockMvc.perform(asAdmin(get(location)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Java and JVM"))
                .andExpect(jsonPath("$.description").value("Language and runtime"))
                .andExpect(jsonPath("$.category").value("BACKEND"))
                .andExpect(jsonPath("$.evaluationCriteria").value("Explains garbage collection trade-offs"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.version").value(0));
    }

    @Test
    void trimsTextAndKeepsLineBreaksInTheEvaluationCriteria() throws Exception {
        mockMvc.perform(asAdmin(json(post(PATH), """
                        {"name": "  Java and JVM ", "description": "  ", "category": "BACKEND",
                         "evaluationCriteria": "  Level 1\\nLevel 2\\n "}
                        """)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Java and JVM"))
                .andExpect(jsonPath("$.description").doesNotExist())
                .andExpect(jsonPath("$.evaluationCriteria").value("Level 1\nLevel 2"));
    }

    @Test
    void rejectsAnActiveCompetencyWithTheSameNameIgnoringCase() throws Exception {
        existing("Java and JVM", CompetencyCategory.BACKEND, true);

        mockMvc.perform(asAdmin(json(post(PATH), VALID_CREATE.replace("Java and JVM", " JAVA AND jvm"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("An active competency named JAVA AND jvm already exists."));
        assertThat(repository.count()).isOne();
    }

    @Test
    void allowsTheNameOfADeactivatedCompetency() throws Exception {
        existing("Java and JVM", CompetencyCategory.BACKEND, false);

        mockMvc.perform(asAdmin(json(post(PATH), VALID_CREATE))).andExpect(status().isCreated());
        assertThat(repository.count()).isEqualTo(2);
    }

    @Test
    void reportsEveryInvalidField() throws Exception {
        mockMvc.perform(asAdmin(json(post(PATH), """
                        {"name": " ", "evaluationCriteria": " "}
                        """)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.errors[*].field").value(contains("category", "evaluationCriteria", "name")));
    }

    @Test
    void reportsAnUnknownCategoryForItsField() throws Exception {
        mockMvc.perform(asAdmin(json(post(PATH), VALID_CREATE.replace("BACKEND", "COOKING"))))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.instance").value(PATH))
                .andExpect(jsonPath("$.errors[*].field").value(contains("category")))
                .andExpect(jsonPath("$.errors[0].message").value("has an invalid value"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "\\u2003", "\\u200b\\n", "a\\u0000b", "a\\uD800"})
    void rejectsEvaluationCriteriaWithoutVisibleCharactersOrWithInvalidCharacters(String criteria)
            throws Exception {
        String body = """
                {"name": "Java", "category": "BACKEND", "evaluationCriteria": "%s"}
                """.formatted(criteria);

        mockMvc.perform(asAdmin(json(post(PATH), body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("evaluationCriteria")));
        assertThat(repository.count()).isZero();
    }

    @Test
    void enforcesMaximumLengths() throws Exception {
        String body = """
                {"name": "%s", "description": "%s", "category": "DATA", "evaluationCriteria": "%s"}
                """.formatted("n".repeat(101), "d".repeat(2001), "c".repeat(4001));

        mockMvc.perform(asAdmin(json(post(PATH), body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("description", "evaluationCriteria", "name")));
    }

    // Update and status

    @Test
    void replacesTheEditableFields() throws Exception {
        String location = mockMvc.perform(asAdmin(json(post(PATH), VALID_CREATE)))
                .andReturn().getResponse().getHeader("Location");

        mockMvc.perform(asAdmin(json(put(location), """
                        {"name": "Distributed Systems", "category": "ARCHITECTURE",
                         "evaluationCriteria": "Discusses consistency models", "version": 0}
                        """)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Distributed Systems"))
                .andExpect(jsonPath("$.description").doesNotExist())
                .andExpect(jsonPath("$.category").value("ARCHITECTURE"))
                .andExpect(jsonPath("$.evaluationCriteria").value("Discusses consistency models"))
                .andExpect(jsonPath("$.version").value(1));
    }

    @Test
    void allowsChangingOnlyTheCaseOfTheName() throws Exception {
        Long id = existing("Java and JVM", CompetencyCategory.BACKEND, true);

        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), VALID_UPDATE.replace("Java Platform", "JAVA and JVM"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("JAVA and JVM"));
    }

    @Test
    void rejectsRenamingAnActiveCompetencyToAnotherActiveName() throws Exception {
        existing("Java Platform", CompetencyCategory.BACKEND, true);
        Long id = existing("Java and JVM", CompetencyCategory.BACKEND, true);

        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), VALID_UPDATE))).andExpect(status().isConflict());
        assertThat(repository.findById(id)).get().returns("Java and JVM", Competency::getName);
    }

    @Test
    void allowsADeactivatedCompetencyToShareAnActiveName() throws Exception {
        existing("Java Platform", CompetencyCategory.BACKEND, true);
        Long id = existing("Java and JVM", CompetencyCategory.BACKEND, false);

        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), VALID_UPDATE))).andExpect(status().isOk());
    }

    @Test
    void rejectsReactivatingWhenAnotherActiveCompetencyHasTheName() throws Exception {
        Long old = existing("Java and JVM", CompetencyCategory.BACKEND, false);
        existing("java and jvm", CompetencyCategory.BACKEND, true);

        mockMvc.perform(asAdmin(json(patch(PATH + "/" + old + "/status"), """
                        {"active": true, "version": 0}
                        """)))
                .andExpect(status().isConflict());
        assertThat(repository.findById(old)).get().returns(false, Competency::isActive);
    }

    @Test
    void deactivatesAndReactivatesACompetency() throws Exception {
        Long id = existing("Java and JVM", CompetencyCategory.BACKEND, true);

        mockMvc.perform(asAdmin(json(patch(PATH + "/" + id + "/status"), VALID_STATUS)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(asAdmin(json(patch(PATH + "/" + id + "/status"), """
                        {"active": true, "version": 1}
                        """)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.version").value(2));
    }

    @Test
    void keepsTheVersionWhenTheStatusDoesNotChange() throws Exception {
        Long id = existing("Java and JVM", CompetencyCategory.BACKEND, true);

        mockMvc.perform(asAdmin(json(patch(PATH + "/" + id + "/status"), """
                        {"active": true, "version": 0}
                        """)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.version").value(0));
    }

    @Test
    void ignoresTheStatusInAnUpdate() throws Exception {
        Long id = existing("Java and JVM", CompetencyCategory.BACKEND, true);

        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), """
                        {"name": "Java", "category": "BACKEND", "evaluationCriteria": "Criteria", "active": false,
                         "version": 0}
                        """)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Java"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.version").value(1));
    }

    @Test
    void rejectsChangesBasedOnAnOutdatedVersion() throws Exception {
        Long id = existing("Java and JVM", CompetencyCategory.BACKEND, true);
        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), VALID_UPDATE))).andExpect(status().isOk());

        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), VALID_UPDATE))).andExpect(status().isConflict());
        mockMvc.perform(asAdmin(json(patch(PATH + "/" + id + "/status"), VALID_STATUS)))
                .andExpect(status().isConflict());
        assertThat(repository.findById(id)).get().returns(true, Competency::isActive);
    }

    @Test
    void requiresTheVersionWhenUpdating() throws Exception {
        Long id = existing("Java and JVM", CompetencyCategory.BACKEND, true);

        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), """
                        {"name": "Java Platform", "category": "BACKEND", "evaluationCriteria": "Memory model"}
                        """)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("version")));
    }

    @Test
    void reportsUnknownCompetencies() throws Exception {
        mockMvc.perform(asAdmin(get(UNKNOWN_ITEM_PATH)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(asAdmin(json(put(UNKNOWN_ITEM_PATH), VALID_UPDATE))).andExpect(status().isNotFound());
        mockMvc.perform(asAdmin(json(patch(UNKNOWN_ITEM_PATH + "/status"), VALID_STATUS)))
                .andExpect(status().isNotFound());
    }

    // List

    @Test
    void listsCompetenciesByNameWithPagination() throws Exception {
        existing("Spring Framework", CompetencyCategory.BACKEND, true);
        existing("Database Design", CompetencyCategory.DATA, true);
        existing("Accessibility", CompetencyCategory.FRONTEND, true);

        mockMvc.perform(asAdmin(get(PATH).param("size", "2")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].name").value(contains("Accessibility", "Database Design")))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));
        mockMvc.perform(asAdmin(get(PATH).param("sort", "category").param("direction", "DESC")))
                .andExpect(jsonPath("$.content[*].name")
                        .value(contains("Accessibility", "Database Design", "Spring Framework")));
    }

    @Test
    void filtersByCategoryStatusAndName() throws Exception {
        existing("Java and JVM", CompetencyCategory.BACKEND, true);
        existing("Java build tools", CompetencyCategory.BACKEND, false);
        existing("JavaScript", CompetencyCategory.FRONTEND, true);
        existing("Database Design", CompetencyCategory.DATA, true);

        mockMvc.perform(asAdmin(get(PATH).param("category", "BACKEND")))
                .andExpect(jsonPath("$.content[*].name").value(contains("Java and JVM", "Java build tools")));
        mockMvc.perform(asAdmin(get(PATH).param("category", "BACKEND").param("active", "true")))
                .andExpect(jsonPath("$.content[*].name").value(contains("Java and JVM")));
        mockMvc.perform(asAdmin(get(PATH).param("search", "java").param("active", "true")))
                .andExpect(jsonPath("$.content[*].name").value(contains("Java and JVM", "JavaScript")));
        mockMvc.perform(asAdmin(get(PATH).param("active", "false")))
                .andExpect(jsonPath("$.content[*].name").value(contains("Java build tools")));
    }

    @ParameterizedTest
    @CsvSource({"category, COOKING", "active, maybe", "sort, evaluationCriteria", "size, 101"})
    void rejectsInvalidQueryParameters(String parameter, String value) throws Exception {
        mockMvc.perform(asAdmin(get(PATH).param(parameter, value)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains(parameter)));
    }

    private Long existing(String name, CompetencyCategory category, boolean active) {
        Competency competency = new Competency(name, null, category, "Criteria for " + name);
        competency.setActive(active);
        return repository.saveAndFlush(competency).getId();
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
        return request.with(csrf()).with(user(admin).roles("TECHNICAL_ADMIN"));
    }
}
