package com.lean.techgauge.seniority;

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
class SeniorityLevelApiTests {

    private static final String PATH = "/api/v1/seniority-levels";
    private static final String UNKNOWN_ITEM_PATH = PATH + "/" + Long.valueOf(Long.MAX_VALUE - 1);
    private static final String VALID_CREATE = """
            {"code": "SENIOR", "name": "Senior", "description": "Works independently", "displayOrder": 3}
            """;
    private static final String VALID_UPDATE = """
            {"name": "Senior II", "displayOrder": 4, "version": 0}
            """;
    private static final String VALID_STATUS = """
            {"active": false, "version": 0}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SeniorityLevelRepository repository;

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

    static Stream<MockHttpServletRequestBuilder> writes() {
        return Stream.of(
                json(post(PATH), VALID_CREATE),
                json(put(UNKNOWN_ITEM_PATH), VALID_UPDATE),
                json(patch(UNKNOWN_ITEM_PATH + "/status"), VALID_STATUS));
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
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.instance").exists());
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
    void everyApplicationRoleCanRead(String role) throws Exception {
        Long id = existing("SENIOR", "Senior", 3, true);

        mockMvc.perform(get(PATH).with(user("test").roles(role))).andExpect(status().isOk());
        mockMvc.perform(get(PATH + "/" + id).with(user("test").roles(role))).andExpect(status().isOk());
    }


    // Create

    @Test
    void createsALevel() throws Exception {
        String location = mockMvc.perform(asAdmin(json(post(PATH), VALID_CREATE)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");

        mockMvc.perform(asAdmin(get(location)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SENIOR"))
                .andExpect(jsonPath("$.name").value("Senior"))
                .andExpect(jsonPath("$.description").value("Works independently"))
                .andExpect(jsonPath("$.displayOrder").value(3))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.version").value(0));
    }

    @Test
    void rejectsADuplicateCode() throws Exception {
        existing("SENIOR", "Senior", 3, true);

        mockMvc.perform(asAdmin(json(post(PATH), VALID_CREATE)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A seniority level with code SENIOR already exists."));
    }

    @Test
    void reportsEveryInvalidField() throws Exception {
        mockMvc.perform(asAdmin(json(post(PATH), """
                        {"code": "senior level", "name": " ", "displayOrder": -1}
                        """)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.instance").value(PATH))
                .andExpect(jsonPath("$.errors[*].field").value(contains("code", "displayOrder", "name")));
    }

    @Test
    void enforcesMaximumLengths() throws Exception {
        String body = """
                {"code": "%s", "name": "%s", "description": "%s", "displayOrder": 1}
                """.formatted("A".repeat(51), "n".repeat(101), "d".repeat(2001));

        mockMvc.perform(asAdmin(json(post(PATH), body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("code", "description", "name")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"\\u2003", "\\u00a0 ", "\\u200b", "Sen\\u0000ior", "Senior\\nLevel", ""})
    void rejectsNamesWithoutVisibleCharactersOrWithControlCharacters(String name) throws Exception {
        String body = """
                {"code": "SENIOR", "name": "%s", "displayOrder": 1}
                """.formatted(name);

        mockMvc.perform(asAdmin(json(post(PATH), body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("name")));
        assertThat(repository.count()).isZero();
    }

    @Test
    void allowsLineBreaksButNoOtherControlCharactersInDescriptions() throws Exception {
        mockMvc.perform(asAdmin(json(post(PATH), """
                        {"code": "SENIOR", "name": "Senior", "description": "a\\u0000b\\u0085", "displayOrder": 1}
                        """)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("description")));

        mockMvc.perform(asAdmin(json(post(PATH), """
                        {"code": "SENIOR", "name": "Senior", "description": "Line 1\\r\\n\\tLine 2", "displayOrder": 1}
                        """)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").value("Line 1\r\n\tLine 2"));
    }

    @Test
    void rejectsUnpairedSurrogatesInsteadOfStoringReplacementCharacters() throws Exception {
        mockMvc.perform(asAdmin(json(post(PATH), """
                        {"code": "SENIOR", "name": "Senior \\uD800", "description": "a\\uDC00b", "displayOrder": 1}
                        """)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("description", "name")));
        assertThat(repository.count()).isZero();
    }

    @Test
    void reportsAJsonValueOfTheWrongTypeForItsField() throws Exception {
        mockMvc.perform(asAdmin(json(post(PATH), VALID_CREATE.replace("3", "\"three\""))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("displayOrder")));
    }

    @Test
    void rejectsMalformedJson() throws Exception {
        mockMvc.perform(asAdmin(json(post(PATH), "{")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    // Update and status

    @Test
    void updatesALevelWithoutChangingItsCode() throws Exception {
        Long id = existing("SENIOR", "Senior", 3, true);

        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), VALID_UPDATE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SENIOR"))
                .andExpect(jsonPath("$.name").value("Senior II"))
                .andExpect(jsonPath("$.displayOrder").value(4))
                .andExpect(jsonPath("$.version").value(1));
    }

    @Test
    void rejectsASecondUpdateWithTheSameVersion() throws Exception {
        Long id = existing("SENIOR", "Senior", 3, true);

        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), VALID_UPDATE))).andExpect(status().isOk());
        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), VALID_UPDATE)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("urn:techgauge:problem:stale-version"));
    }

    @Test
    void replacesTheEditableFieldsAndIgnoresTheCode() throws Exception {
        String location = mockMvc.perform(asAdmin(json(post(PATH), VALID_CREATE)))
                .andReturn().getResponse().getHeader("Location");

        mockMvc.perform(asAdmin(json(put(location), """
                        {"code": "OTHER", "name": "Senior II", "displayOrder": 4, "version": 0}
                        """)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SENIOR"))
                .andExpect(jsonPath("$.description").doesNotExist());
    }

    @Test
    void reportsUnknownLevelsWhenWriting() throws Exception {
        mockMvc.perform(asAdmin(json(put(UNKNOWN_ITEM_PATH), VALID_UPDATE)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(asAdmin(json(patch(UNKNOWN_ITEM_PATH + "/status"), VALID_STATUS)))
                .andExpect(status().isNotFound());
    }

    @Test
    void requiresTheVersionWhenUpdating() throws Exception {
        Long id = existing("SENIOR", "Senior", 3, true);

        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), """
                        {"name": "Senior II", "displayOrder": 4}
                        """)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("version")));
    }

    @Test
    void deactivatesAndReactivatesALevel() throws Exception {
        Long id = existing("SENIOR", "Senior", 3, true);

        mockMvc.perform(asAdmin(json(patch(PATH + "/" + id + "/status"), VALID_STATUS)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(asAdmin(json(patch(PATH + "/" + id + "/status"), """
                        {"active": true, "version": 1}
                        """)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void rejectsAStatusChangeBasedOnAnOutdatedVersion() throws Exception {
        Long id = existing("SENIOR", "Senior", 3, true);
        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), VALID_UPDATE))).andExpect(status().isOk());

        mockMvc.perform(asAdmin(json(patch(PATH + "/" + id + "/status"), VALID_STATUS)))
                .andExpect(status().isConflict());
        assertThat(repository.findById(id)).get().returns(true, SeniorityLevel::isActive);
    }

    @Test
    void keepsTheVersionWhenTheStatusDoesNotChange() throws Exception {
        Long id = existing("SENIOR", "Senior", 3, true);

        mockMvc.perform(asAdmin(json(patch(PATH + "/" + id + "/status"), """
                        {"active": true, "version": 0}
                        """)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.version").value(0));
    }

    // Read

    @Test
    void reportsMissingAndMalformedIds() throws Exception {
        mockMvc.perform(asAdmin(get(UNKNOWN_ITEM_PATH)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        // Not a number, and a number beyond the range of IDs
        for (String id : List.of("not-a-number", "99999999999999999999")) {
            mockMvc.perform(asAdmin(get(PATH + "/" + id)))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.errors[*].field").value(contains("id")));
        }
    }

    @Test
    void listsLevelsInDisplayOrderWithPagination() throws Exception {
        existing("SENIOR", "Senior", 3, true);
        existing("JUNIOR", "Junior", 1, true);
        existing("MID", "Mid-level", 2, true);

        mockMvc.perform(asAdmin(get(PATH).param("size", "2")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].code").value(contains("JUNIOR", "MID")))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));
        mockMvc.perform(asAdmin(get(PATH).param("sort", "code").param("direction", "DESC")))
                .andExpect(jsonPath("$.content[*].code").value(contains("SENIOR", "MID", "JUNIOR")));
    }

    @Test
    void filtersByStatusAndName() throws Exception {
        existing("SENIOR", "Senior", 3, true);
        existing("OLD_SENIOR", "Senior (old)", 4, false);
        existing("JUNIOR", "Junior", 1, true);

        mockMvc.perform(asAdmin(get(PATH).param("active", "true").param("search", "SENI")))
                .andExpect(jsonPath("$.content[*].code").value(contains("SENIOR")));
        mockMvc.perform(asAdmin(get(PATH).param("search", "%")))
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(asAdmin(get(PATH).param("search", "seni")))
                .andExpect(jsonPath("$.content[*].code").value(contains("SENIOR", "OLD_SENIOR")));
        mockMvc.perform(asAdmin(get(PATH).param("active", "false")))
                .andExpect(jsonPath("$.content[*].code").value(contains("OLD_SENIOR")));
    }

    @ParameterizedTest
    @CsvSource({"size, 101", "size, 0", "page, -1", "sort, version", "direction, SIDEWAYS", "active, maybe"})
    void rejectsInvalidQueryParameters(String parameter, String value) throws Exception {
        mockMvc.perform(asAdmin(get(PATH).param(parameter, value)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains(parameter)));
    }

    @Test
    void rejectsControlCharactersInSearchTerms() throws Exception {
        mockMvc.perform(asAdmin(get(PATH).param("search", "a\u0000b")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("search")));
    }

    private Long existing(String code, String name, int displayOrder, boolean active) {
        SeniorityLevel level = new SeniorityLevel(code, name, null, displayOrder);
        level.setActive(active);
        return repository.saveAndFlush(level).getId();
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
        return request.with(csrf()).with(user(admin).roles("TECHNICAL_ADMIN"));
    }
}
