package com.lean.techgauge.user;

import com.lean.techgauge.TestcontainersConfiguration;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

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

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class UserApiTests {

    private static final String PATH = "/api/v1/users";
    private static final String UNKNOWN_ITEM_PATH = PATH + "/" + Long.valueOf(Long.MAX_VALUE - 1);
    private static final String PASSWORD = "correct horse battery";
    /** The ID of the calling administrator, who is not a stored user. */
    private static final Long ADMIN_ID = Long.valueOf(Long.MAX_VALUE - 99);
    private static final String BESIDES_THE_ACTOR = " where id <> " + ADMIN_ID;
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository repository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private UserTestData data;

    @BeforeEach
    void setUp() {
        data = new UserTestData(jdbcTemplate);
        data.actor(ADMIN_ID);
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
                json(post(PATH), JSON.writeValueAsString(createBody("ada@example.com", "TECHNICAL_ADMIN"))),
                json(put(UNKNOWN_ITEM_PATH), JSON.writeValueAsString(updateBody("ada@example.com", 0))),
                json(put(UNKNOWN_ITEM_PATH + "/roles"), "{\"roles\": [\"HR\"], \"version\": 0}"),
                json(patch(UNKNOWN_ITEM_PATH + "/status"), "{\"active\": false, \"version\": 0}"),
                json(post(UNKNOWN_ITEM_PATH + "/password-reset"),
                        "{\"temporaryPassword\": \"%s\", \"version\": 0}".formatted(PASSWORD)));
    }

    @ParameterizedTest
    @MethodSource("allRequests")
    void rejectsUnauthenticatedRequests(MockHttpServletRequestBuilder request) throws Exception {
        mockMvc.perform(request.with(csrf()))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        assertThat(storedUsers()).isZero();
    }

    @ParameterizedTest
    @MethodSource("allRequests")
    void rejectsUsersWithoutAnApplicationRole(MockHttpServletRequestBuilder request) throws Exception {
        mockMvc.perform(request.with(csrf()).with(user("test").authorities(List.of())))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        assertThat(storedUsers()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"HR", "INTERVIEWER", "HIRING_MANAGER"})
    void onlyTechnicalAdminsCanManageUsers(String role) throws Exception {
        Long id = data.user("grace@example.com", "Grace", "Hopper", true, ApplicationRole.HR);

        List<MockHttpServletRequestBuilder> requests = new ArrayList<>(allRequests().toList());
        requests.add(get(PATH + "/" + id));
        requests.add(json(patch(PATH + "/" + id + "/status"), "{\"active\": false, \"version\": 0}"));
        for (MockHttpServletRequestBuilder request : requests) {
            mockMvc.perform(request.with(csrf()).with(user("test").roles(role)))
                    .andExpect(status().isForbidden());
        }
        assertThat(storedUsers()).isOne();
        assertThat(repository.findById(id).orElseThrow().isActive()).isTrue();
    }


    /** Without a user ID the rules about one's own account could not be checked, so the request is refused. */
    @Test
    void refusesChangesByCallersWithoutAUserId() throws Exception {
        Long id = data.administrator("ada@example.com");
        data.administrator("grace@example.com");

        List<MockHttpServletRequestBuilder> requests = List.of(
                json(post(PATH), JSON.writeValueAsString(createBody("alan@example.com", "HR"))),
                json(put(PATH + "/" + id), JSON.writeValueAsString(updateBody("ada.king@example.com", 0))),
                json(put(PATH + "/" + id + "/roles"), "{\"roles\": [\"HR\"], \"version\": 0}"),
                json(patch(PATH + "/" + id + "/status"), "{\"active\": false, \"version\": 0}"),
                json(post(PATH + "/" + id + "/password-reset"),
                        "{\"temporaryPassword\": \"%s\", \"version\": 0}".formatted(PASSWORD)));
        for (MockHttpServletRequestBuilder request : requests) {
            mockMvc.perform(request.with(csrf()).with(user("admin").roles("TECHNICAL_ADMIN")))
                    .andExpect(status().isForbidden())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        }
        assertThat(storedUsers()).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("select count(*) from app_user where version = 0 and active",
                Integer.class)).isEqualTo(2);
    }

    // Create

    @Test
    void createsAUserWithATemporaryPassword() throws Exception {
        Map<String, Object> body = createBody("Ada.Lovelace@Example.COM", "HIRING_MANAGER", "INTERVIEWER", "HR");
        body.put("firstName", " Ada ");
        body.put("lastName", " Lovelace ");

        String location = mockMvc.perform(asAdmin(json(post(PATH), JSON.writeValueAsString(body))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.temporaryPassword").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn().getResponse().getHeader("Location");

        mockMvc.perform(asAdmin(get(location)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ada.lovelace@example.com"))
                .andExpect(jsonPath("$.firstName").value("Ada"))
                .andExpect(jsonPath("$.lastName").value("Lovelace"))
                .andExpect(jsonPath("$.roles").value(contains("HR", "INTERVIEWER", "HIRING_MANAGER")))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.mustChangePassword").value(true))
                .andExpect(jsonPath("$.locked").value(false))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        String hash = jdbcTemplate.queryForObject("select password_hash from app_user" + BESIDES_THE_ACTOR,
                String.class);
        assertThat(hash).startsWith("{bcrypt}").doesNotContain(PASSWORD);
        assertThat(passwordEncoder.matches(PASSWORD, hash)).isTrue();
    }

    @Test
    void reportsEveryInvalidField() throws Exception {
        mockMvc.perform(asAdmin(json(post(PATH), JSON.writeValueAsString(Map.of(
                        "email", "not-an-email",
                        "firstName", " ",
                        "roles", List.of(),
                        "temporaryPassword", "too short")))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(containsInAnyOrder(
                        "email", "email", "firstName", "lastName", "roles", "temporaryPassword")));
    }

    @ParameterizedTest
    @ValueSource(strings = {" ada@example.com", "ada@example", "ada@@example.com", "ada lovelace@example.com",
            "İnci@example.com", "ada@exämple.com"})
    void rejectsInvalidEmails(String email) throws Exception {
        mockMvc.perform(asAdmin(json(post(PATH), JSON.writeValueAsString(createBody(email, "HR")))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("email"));
        assertThat(storedUsers()).isZero();
    }

    @Test
    void rejectsUnknownRoles() throws Exception {
        mockMvc.perform(asAdmin(json(post(PATH), JSON.writeValueAsString(createBody("ada@example.com", "ADMIN")))))
                .andExpect(status().isBadRequest());
        assertThat(storedUsers()).isZero();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "'            '                                           | must contain visible characters",
            "ada@example.com                                          | must not be the email address",
            "' ADA@example.com '                                      | must not be the email address"
    })
    void appliesThePasswordRules(String password, String message) throws Exception {
        Map<String, Object> body = createBody("ada@example.com", "HR");
        body.put("temporaryPassword", password);

        mockMvc.perform(asAdmin(json(post(PATH), JSON.writeValueAsString(body))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("temporaryPassword"))
                .andExpect(jsonPath("$.errors[0].message").value(message));
        assertThat(storedUsers()).isZero();
    }

    @Test
    void limitsPasswordsToTheBytesThatBCryptUses() throws Exception {
        Map<String, Object> body = createBody("ada@example.com", "HR");
        body.put("temporaryPassword", "é".repeat(37));

        mockMvc.perform(asAdmin(json(post(PATH), JSON.writeValueAsString(body))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("must not be longer than 72 bytes in UTF-8"));
        body.put("temporaryPassword", "é".repeat(36));
        mockMvc.perform(asAdmin(json(post(PATH), JSON.writeValueAsString(body)))).andExpect(status().isCreated());
    }

    @Test
    void acceptsPasswordsOfTwelveToSixtyFourCharacters() throws Exception {
        for (String password : List.of("a".repeat(12), "a".repeat(64))) {
            Map<String, Object> body = createBody(password.length() + "@example.com", "HR");
            body.put("temporaryPassword", password);
            mockMvc.perform(asAdmin(json(post(PATH), JSON.writeValueAsString(body)))).andExpect(status().isCreated());
        }
        for (String password : List.of("a".repeat(11), "a".repeat(65))) {
            Map<String, Object> body = createBody("other@example.com", "HR");
            body.put("temporaryPassword", password);
            mockMvc.perform(asAdmin(json(post(PATH), JSON.writeValueAsString(body))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[*].field").value(contains("temporaryPassword")));
        }
    }

    @Test
    void rejectsADuplicateEmailIgnoringCase() throws Exception {
        data.user("ada@example.com", "Ada", "Lovelace", false, ApplicationRole.HR);

        mockMvc.perform(asAdmin(json(post(PATH), JSON.writeValueAsString(createBody("ADA@example.com", "HR")))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A user with the email ada@example.com already exists."));
        assertThat(storedUsers()).isOne();
    }

    // Update

    @Test
    void updatesEmailAndNames() throws Exception {
        Long id = data.user("ada@example.com", "Ada", "Lovelace", true, ApplicationRole.HR);
        Map<String, Object> body = updateBody("Ada.King@Example.com", 0);
        body.put("firstName", "Augusta Ada");
        body.put("lastName", "King");

        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), JSON.writeValueAsString(body))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ada.king@example.com"))
                .andExpect(jsonPath("$.firstName").value("Augusta Ada"))
                .andExpect(jsonPath("$.lastName").value("King"))
                .andExpect(jsonPath("$.roles").value(contains("HR")))
                .andExpect(jsonPath("$.version").value(1));
    }

    @Test
    void anUpdateWithoutChangesKeepsTheVersion() throws Exception {
        Long id = data.user("ada@example.com", "Ada", "Lovelace", true, ApplicationRole.HR);

        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), JSON.writeValueAsString(updateBody("ADA@example.com", 0)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(0));
    }

    @Test
    void rejectsAnEmailOfAnotherUser() throws Exception {
        Long id = data.user("ada@example.com", "Ada", "Lovelace", true, ApplicationRole.HR);
        data.user("grace@example.com", "Grace", "Hopper", true, ApplicationRole.HR);

        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), JSON.writeValueAsString(updateBody("grace@example.com", 0)))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A user with the email grace@example.com already exists."));
    }

    @Test
    void rejectsChangesBasedOnAnOutdatedVersion() throws Exception {
        Long id = data.user("ada@example.com", "Ada", "Lovelace", true, ApplicationRole.HR);
        jdbcTemplate.update("update app_user set version = 1 where id = ?", id);

        mockMvc.perform(asAdmin(json(put(PATH + "/" + id), JSON.writeValueAsString(updateBody("ada@example.com", 0)))))
                .andExpect(status().isConflict());
        replaceRoles(id, 0, "INTERVIEWER").andExpect(status().isConflict());
        changeStatus(id, false, 0).andExpect(status().isConflict());
        resetPassword(id, 0).andExpect(status().isConflict());
        assertThat(jdbcTemplate.queryForList("select role from app_user_role", String.class)).containsExactly("HR");
        assertThat(jdbcTemplate.queryForObject("select password_hash from app_user" + BESIDES_THE_ACTOR, String.class))
                .isEqualTo(UserTestData.UNUSABLE_HASH);
    }

    @Test
    void returnsNotFoundForUnknownUsers() throws Exception {
        mockMvc.perform(asAdmin(get(UNKNOWN_ITEM_PATH)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(asAdmin(json(put(UNKNOWN_ITEM_PATH), JSON.writeValueAsString(updateBody("a@example.com", 0)))))
                .andExpect(status().isNotFound());
        replaceRoles(Long.valueOf(Long.MAX_VALUE - 1), 0, "HR").andExpect(status().isNotFound());
        changeStatus(Long.valueOf(Long.MAX_VALUE - 1), false, 0).andExpect(status().isNotFound());
        resetPassword(Long.valueOf(Long.MAX_VALUE - 1), 0).andExpect(status().isNotFound());
    }

    // Roles

    @Test
    void replacesRolesAndKeepsTheAssignmentTimeOfKeptRoles() throws Exception {
        Long id = data.user("ada@example.com", "Ada", "Lovelace", true, ApplicationRole.HR, ApplicationRole.INTERVIEWER);
        jdbcTemplate.update("update app_user_role set assigned_at = now() - interval '1 day' where user_id = ?", id);
        Timestamp interviewerAssigned = assignedAt(id).get("INTERVIEWER");

        replaceRoles(id, 0, "INTERVIEWER", "HIRING_MANAGER")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles").value(contains("INTERVIEWER", "HIRING_MANAGER")))
                .andExpect(jsonPath("$.version").value(1));

        Map<String, Timestamp> assigned = assignedAt(id);
        assertThat(assigned).containsOnlyKeys("HIRING_MANAGER", "INTERVIEWER");
        assertThat(assigned.get("INTERVIEWER")).isEqualTo(interviewerAssigned);
        assertThat(assigned.get("HIRING_MANAGER")).isAfter(interviewerAssigned);
    }

    @Test
    void replacingRolesWithTheSameRolesKeepsTheVersion() throws Exception {
        Long id = data.user("ada@example.com", "Ada", "Lovelace", true, ApplicationRole.HR, ApplicationRole.INTERVIEWER);

        replaceRoles(id, 0, "INTERVIEWER", "HR", "HR")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(0));
    }

    @Test
    void requiresAtLeastOneRole() throws Exception {
        Long id = data.user("ada@example.com", "Ada", "Lovelace", true, ApplicationRole.HR);

        replaceRoles(id, 0)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("roles")));
    }

    // Status

    @Test
    void deactivatesAndReactivatesUsers() throws Exception {
        Long id = data.user("ada@example.com", "Ada", "Lovelace", true, ApplicationRole.HR);
        jdbcTemplate.update("update app_user set tokens_valid_from = now() - interval '1 day'");

        changeStatus(id, false, 0).andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.version").value(1));
        // Deactivation ends all logins; reactivation does not bring them back
        Timestamp deactivatedAt = tokensValidFrom();
        assertThat(deactivatedAt.toInstant()).isAfter(Instant.now().minusSeconds(60));
        changeStatus(id, false, 1).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        changeStatus(id, true, 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.version").value(2));
        assertThat(tokensValidFrom()).isEqualTo(deactivatedAt);
        assertThat(storedUsers()).isOne();
    }

    // Administrator rules

    @Test
    void administratorsCannotDeactivateThemselvesOrRemoveTheirOwnAdministratorRole() throws Exception {
        Long self = data.administrator("ada@example.com");
        data.administrator("grace@example.com");

        mockMvc.perform(asUser(self, json(patch(PATH + "/" + self + "/status"), "{\"active\": false, \"version\": 0}")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("You cannot deactivate your own account."));
        mockMvc.perform(asUser(self, json(put(PATH + "/" + self + "/roles"), "{\"roles\": [\"HR\"], \"version\": 0}")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("You cannot remove your own technical administrator role."));
        mockMvc.perform(asUser(self, json(put(PATH + "/" + self + "/roles"),
                        "{\"roles\": [\"TECHNICAL_ADMIN\", \"HR\"], \"version\": 0}")))
                .andExpect(status().isOk());
    }

    @Test
    void keepsTheLastActiveAdministrator() throws Exception {
        Long last = data.administrator("ada@example.com");
        data.user("old@example.com", "Old", "Admin", false, ApplicationRole.TECHNICAL_ADMIN);

        changeStatus(last, false, 0)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("At least one active technical administrator must remain."));
        replaceRoles(last, 0, "HR")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("At least one active technical administrator must remain."));

        Long other = data.administrator("grace@example.com");
        changeStatus(last, false, 0).andExpect(status().isOk());
        replaceRoles(other, 0, "HR").andExpect(status().isConflict());
    }

    @Test
    void inactiveAdministratorsCanLoseTheAdministratorRole() throws Exception {
        data.administrator("ada@example.com");
        Long inactive = data.user("old@example.com", "Old", "Admin", false, ApplicationRole.TECHNICAL_ADMIN);

        replaceRoles(inactive, 0, "HR").andExpect(status().isOk()).andExpect(jsonPath("$.roles").value(contains("HR")));
    }

    // Password reset

    @Test
    void resetsThePasswordAndEndsALockout() throws Exception {
        Long id = data.user("ada@example.com", "Ada", "Lovelace", true, ApplicationRole.HR);
        jdbcTemplate.update("""
                update app_user set failed_login_attempts = 5, locked_until = now() + interval '10 minutes',
                    password_changed_at = now() - interval '1 day'
                where id = ?""", id);
        Timestamp changedBefore = jdbcTemplate.queryForObject(
                "select password_changed_at from app_user" + BESIDES_THE_ACTOR, Timestamp.class);
        mockMvc.perform(asAdmin(get(PATH + "/" + id))).andExpect(jsonPath("$.locked").value(true));

        resetPassword(id, 0)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(true))
                .andExpect(jsonPath("$.locked").value(false))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.temporaryPassword").doesNotExist());

        Map<String, Object> row = jdbcTemplate.queryForMap("select password_hash, failed_login_attempts, "
                + "locked_until, password_changed_at, tokens_valid_from from app_user" + BESIDES_THE_ACTOR);
        assertThat(passwordEncoder.matches(PASSWORD, (String) row.get("password_hash"))).isTrue();
        assertThat(row.get("failed_login_attempts")).isEqualTo(0);
        assertThat(row.get("locked_until")).isNull();
        assertThat((Timestamp) row.get("password_changed_at")).isAfter(changedBefore);
        assertThat(row.get("tokens_valid_from")).isEqualTo(row.get("password_changed_at"));
    }

    private Timestamp tokensValidFrom() {
        return jdbcTemplate.queryForObject("select tokens_valid_from from app_user" + BESIDES_THE_ACTOR,
                Timestamp.class);
    }

    @Test
    void appliesThePasswordRulesOnReset() throws Exception {
        Long id = data.user("ada.lovelace@example.com", "Ada", "Lovelace", true, ApplicationRole.HR);

        for (String password : List.of("short", "ada.lovelace@example.com")) {
            mockMvc.perform(asAdmin(json(post(PATH + "/" + id + "/password-reset"),
                            JSON.writeValueAsString(Map.of("temporaryPassword", password, "version", 0)))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[*].field").value(contains("temporaryPassword")));
        }
        assertThat(jdbcTemplate.queryForObject("select password_hash from app_user" + BESIDES_THE_ACTOR, String.class))
                .isEqualTo(UserTestData.UNUSABLE_HASH);
    }

    // List

    @Test
    void listsAndFiltersUsers() throws Exception {
        // Not listed: reading writes no audit entry
        jdbcTemplate.update("delete from app_user where id = ?", ADMIN_ID);
        data.user("ada@example.com", "Ada", "Lovelace", true, ApplicationRole.HR, ApplicationRole.INTERVIEWER);
        data.user("grace@example.com", "Grace", "Hopper", false, ApplicationRole.INTERVIEWER);
        data.user("alan@sample.org", "Alan", "Turing", true, ApplicationRole.TECHNICAL_ADMIN);

        mockMvc.perform(asAdmin(get(PATH).param("size", "2")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].lastName").value(contains("Hopper", "Lovelace")))
                .andExpect(jsonPath("$.content[1].roles").value(contains("HR", "INTERVIEWER")))
                .andExpect(jsonPath("$.content[0].passwordHash").doesNotExist())
                .andExpect(jsonPath("$.totalElements").value(3));
        expectLastNames(get(PATH).param("role", "INTERVIEWER"), "Hopper", "Lovelace");
        expectLastNames(get(PATH).param("active", "false"), "Hopper");
        expectLastNames(get(PATH).param("search", "ADA LOVE"), "Lovelace");
        expectLastNames(get(PATH).param("search", "SAMPLE.org"), "Turing");
        expectLastNames(get(PATH).param("sort", "email"), "Lovelace", "Turing", "Hopper");
        expectLastNames(get(PATH).param("sort", "createdAt").param("direction", "DESC").param("role", "HR"),
                "Lovelace");
    }

    @ParameterizedTest
    @CsvSource({"role, ADMIN", "active, maybe", "sort, password", "size, 101"})
    void rejectsInvalidQueryParameters(String parameter, String value) throws Exception {
        mockMvc.perform(asAdmin(get(PATH).param(parameter, value)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains(parameter)));
    }

    // Helpers

    private Map<String, Timestamp> assignedAt(Long id) {
        Map<String, Timestamp> assigned = new LinkedHashMap<>();
        jdbcTemplate.query("select role, assigned_at from app_user_role where user_id = ?",
                row -> {
                    assigned.put(row.getString("role"), row.getTimestamp("assigned_at"));
                }, id);
        return assigned;
    }

    private void expectLastNames(MockHttpServletRequestBuilder request, String... lastNames) throws Exception {
        mockMvc.perform(asAdmin(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].lastName").value(contains(lastNames)));
    }

    private ResultActions replaceRoles(Long id, long version, String... roles) throws Exception {
        return mockMvc.perform(asAdmin(json(put(PATH + "/" + id + "/roles"),
                JSON.writeValueAsString(Map.of("roles", List.of(roles), "version", version)))));
    }

    private ResultActions changeStatus(Long id, boolean active, long version) throws Exception {
        return mockMvc.perform(asAdmin(json(patch(PATH + "/" + id + "/status"),
                "{\"active\": %s, \"version\": %d}".formatted(active, version))));
    }

    private ResultActions resetPassword(Long id, long version) throws Exception {
        return mockMvc.perform(asAdmin(json(post(PATH + "/" + id + "/password-reset"),
                JSON.writeValueAsString(Map.of("temporaryPassword", PASSWORD, "version", version)))));
    }

    private static Map<String, Object> createBody(String email, String... roles) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("email", email);
        body.put("firstName", "Ada");
        body.put("lastName", "Lovelace");
        body.put("roles", List.of(roles));
        body.put("temporaryPassword", PASSWORD);
        return body;
    }

    private static Map<String, Object> updateBody(String email, long version) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("email", email);
        body.put("firstName", "Ada");
        body.put("lastName", "Lovelace");
        body.put("version", version);
        return body;
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    /** An administrator who is not one of the test's stored users. */
    /** The users stored by the test, without the acting administrator. */
    private long storedUsers() {
        return repository.count() - 1;
    }

    private static MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
        return request.with(csrf()).with(user(ADMIN_ID.toString()).roles("TECHNICAL_ADMIN"));
    }

    /** A stored administrator, identified by user ID as after login. */
    private static MockHttpServletRequestBuilder asUser(Long id, MockHttpServletRequestBuilder request) {
        return request.with(csrf()).with(user(id.toString()).roles("TECHNICAL_ADMIN"));
    }
}
