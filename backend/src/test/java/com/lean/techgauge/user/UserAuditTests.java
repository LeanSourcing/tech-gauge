package com.lean.techgauge.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lean.techgauge.TestcontainersConfiguration;
import com.lean.techgauge.audit.AuditEntries;
import com.lean.techgauge.common.InvalidFieldException;
import com.lean.techgauge.common.RequestId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Changes to users and their roles are audited, without names, emails or passwords (AUD A4, A6, A7). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class UserAuditTests {

    private static final String PATH = "/api/v1/users";
    private static final String TEMPORARY = "temporary password 1";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserService users;

    @Autowired
    private UserCredentials credentials;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private UserTestData data;
    private AuditEntries entries;
    private Long admin;

    @BeforeEach
    void setUp() {
        data = new UserTestData(jdbcTemplate);
        entries = new AuditEntries(jdbcTemplate);
        admin = data.administrator("admin@example.com");
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    @Test
    void recordsTheNewUserWithTheRolesButNotTheEmailOrPassword() throws Exception {
        MvcResult result = asAdmin(post(PATH), """
                {"email": "ada@example.com", "firstName": "Ada", "lastName": "Lovelace",
                 "roles": ["INTERVIEWER", "HR"], "temporaryPassword": "%s"}
                """.formatted(TEMPORARY)).andExpect(status().isCreated()).andReturn();
        Long ada = JsonPath.<Integer>read(result.getResponse().getContentAsString(), "$.id").longValue();

        AuditEntries.Entry entry = entries.single();
        assertThat(entry.actorUserId()).isEqualTo(admin);
        assertThat(entry.action()).isEqualTo("USER_CREATED");
        assertThat(entry.entityType()).isEqualTo("USER");
        assertThat(entry.entityId()).isEqualTo(ada);
        assertThat(entry.requestId()).isEqualTo(result.getResponse().getHeader(RequestId.HEADER));
        assertThat(entry.details()).isEqualTo(Map.of("roles", List.of("HR", "INTERVIEWER")));
        assertThat(entry.rawDetails()).doesNotContainIgnoringCase("ada").doesNotContain("password");
    }

    @Test
    void recordsEachChangeAndNothingForChangesThatChangeNothing() throws Exception {
        Long ada = data.user("ada@example.com", "Ada", "Lovelace", true, ApplicationRole.HR);

        asAdmin(put(PATH + "/" + ada), """
                {"email": "ADA.KING@example.com", "firstName": "Ada", "lastName": "King", "version": 0}
                """).andExpect(status().isOk());
        asAdmin(put(PATH + "/" + ada), """
                {"email": "ada.king@example.com", "firstName": " Ada ", "lastName": "King", "version": 1}
                """).andExpect(status().isOk());
        asAdmin(put(PATH + "/" + ada + "/roles"), "{\"roles\": [\"INTERVIEWER\", \"HR\"], \"version\": 1}")
                .andExpect(status().isOk());
        asAdmin(put(PATH + "/" + ada + "/roles"), "{\"roles\": [\"HR\", \"INTERVIEWER\"], \"version\": 2}")
                .andExpect(status().isOk());
        asAdmin(patch(PATH + "/" + ada + "/status"), "{\"active\": false, \"version\": 2}").andExpect(status().isOk());
        asAdmin(patch(PATH + "/" + ada + "/status"), "{\"active\": false, \"version\": 3}").andExpect(status().isOk());
        asAdmin(patch(PATH + "/" + ada + "/status"), "{\"active\": true, \"version\": 3}").andExpect(status().isOk());
        asAdmin(post(PATH + "/" + ada + "/password-reset"), "{\"temporaryPassword\": \"%s\", \"version\": 4}"
                .formatted(TEMPORARY)).andExpect(status().isOk());

        List<AuditEntries.Entry> all = entries.all();
        assertThat(all).extracting(AuditEntries.Entry::action).containsExactly("USER_UPDATED", "USER_ROLES_CHANGED",
                "USER_DEACTIVATED", "USER_ACTIVATED", "USER_PASSWORD_RESET");
        assertThat(all).allSatisfy(entry -> {
            assertThat(entry.entityId()).isEqualTo(ada);
            assertThat(entry.actorUserId()).isEqualTo(admin);
            assertThat(entry.rawDetails() == null ? "" : entry.rawDetails())
                    .doesNotContainIgnoringCase("ada").doesNotContain("King", "password");
        });
        assertThat(all.get(0).details()).isEqualTo(Map.of("changed", List.of("email", "lastName")));
        assertThat(all.get(1).details()).isEqualTo(Map.of("from", List.of("HR"), "to", List.of("HR", "INTERVIEWER")));
        assertThat(all.subList(2, 5)).allSatisfy(entry -> assertThat(entry.rawDetails()).isNull());
    }

    @Test
    void recordsNothingForARefusedChange() throws Exception {
        Long ada = data.user("ada@example.com", "Ada", "Lovelace", true, ApplicationRole.HR);

        asAdmin(put(PATH + "/" + ada), "{\"email\": \"a@example.com\", \"firstName\": \"A\", \"lastName\": \"B\", "
                + "\"version\": 7}").andExpect(status().isConflict());
        // Administrators cannot deactivate themselves
        asAdmin(patch(PATH + "/" + admin + "/status"), "{\"active\": false, \"version\": 0}")
                .andExpect(status().isConflict());
        asAdmin(post(PATH + "/" + ada + "/password-reset"), "{\"temporaryPassword\": \"ada@example.com\", "
                + "\"version\": 0}").andExpect(status().isBadRequest());

        assertThat(entries.all()).isEmpty();
    }

    @Test
    void recordsTheUsersOwnPasswordChangeButNotAWrongCurrentPassword() {
        Long ada = jdbcTemplate.queryForObject("""
                insert into app_user (email, first_name, last_name, password_hash, must_change_password,
                    password_changed_at, failed_login_attempts, active, version, created_at, updated_at)
                values ('ada@example.com', 'Ada', 'Lovelace', ?, false, now(), 0, true, 0, now(), now())
                returning id
                """, Long.class, passwordEncoder.encode("current password 1"));

        assertThatThrownBy(() -> credentials.changePassword(ada, "wrong password 1", "new password 123"))
                .isInstanceOf(InvalidFieldException.class);
        assertThat(entries.all()).isEmpty();

        credentials.changePassword(ada, "current password 1", "new password 123");

        AuditEntries.Entry entry = entries.single();
        assertThat(entry.actorUserId()).isEqualTo(ada);
        assertThat(entry.action()).isEqualTo("USER_PASSWORD_CHANGED");
        assertThat(entry.entityId()).isEqualTo(ada);
        assertThat(entry.rawDetails()).isNull();
    }

    @Test
    void keepsTheUserWhenTheAuditEntryCannotBeWritten() throws Exception {
        Long ada = data.user("ada@example.com", "Ada", "Lovelace", true, ApplicationRole.HR);
        AuditEntries.refuseAction(jdbcTemplate, "USER_UPDATED", () -> asAdmin(put(PATH + "/" + ada), """
                {"email": "ada@example.com", "firstName": "Ada", "lastName": "King", "version": 0}
                """).andExpect(status().isInternalServerError()));

        // The change and its entry are one transaction (AUD A3)
        assertThat(jdbcTemplate.queryForObject("select last_name || ':' || version from app_user where id = ?",
                String.class, ada)).isEqualTo("Lovelace:0");
        assertThat(entries.all()).isEmpty();
    }

    @Test
    void keepsThePasswordWhenTheAuditEntryCannotBeWritten() throws Exception {
        Long ada = jdbcTemplate.queryForObject("""
                insert into app_user (email, first_name, last_name, password_hash, must_change_password,
                    password_changed_at, failed_login_attempts, active, version, created_at, updated_at)
                values ('ada@example.com', 'Ada', 'Lovelace', ?, false, now(), 0, true, 0, now(), now())
                returning id
                """, Long.class, passwordEncoder.encode("current password 1"));
        AuditEntries.refuseAction(jdbcTemplate, "USER_PASSWORD_CHANGED", () ->
                assertThatThrownBy(() -> credentials.changePassword(ada, "current password 1", "new password 123"))
                        .isInstanceOf(DataIntegrityViolationException.class));

        // Saved in one transaction with its entry, which failed: the old password still works
        String hash = jdbcTemplate.queryForObject("select password_hash from app_user where id = ?", String.class,
                ada);
        assertThat(passwordEncoder.matches("current password 1", hash)).isTrue();
        assertThat(jdbcTemplate.queryForObject("select version from app_user where id = ?", Long.class, ada))
                .isZero();
        assertThat(entries.all()).isEmpty();
    }

    @Test
    void recordsTheFirstAdministratorWithoutAnActor() {
        jdbcTemplate.update("update app_user set active = false where id = ?", admin);

        assertThat(users.createFirstAdministrator("first@example.com", "first admin password", "First", "Admin"))
                .isTrue();

        AuditEntries.Entry entry = entries.single();
        assertThat(entry.actorUserId()).isNull();
        assertThat(entry.action()).isEqualTo("FIRST_ADMINISTRATOR_CREATED");
        assertThat(entry.entityId()).isEqualTo(jdbcTemplate.queryForObject(
                "select id from app_user where email = 'first@example.com'", Long.class));
        assertThat(entry.requestId()).isNull();
    }

    private ResultActions asAdmin(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body)
                .with(csrf()).with(user(String.valueOf(admin)).roles("TECHNICAL_ADMIN")));
    }
}
