package com.lean.techgauge.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lean.techgauge.TestcontainersConfiguration;
import jakarta.persistence.EntityManagerFactory;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Reading the audit log (Step 50, AUD N1-N9). Ada (an administrator) and Grace (HR, later deactivated) acted; one
 * entry was written by the application itself. The entries are written directly, at chosen times.
 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuditLogApiTests {

    private static final String PATH = "/api/v1/audit-logs";
    private static final Instant T1 = Instant.parse("2026-12-01T09:00:00Z");
    private static final Instant T2 = Instant.parse("2026-12-02T09:00:00Z");
    private static final Instant T3 = Instant.parse("2026-12-03T09:00:00Z");
    private static final Instant T4 = Instant.parse("2026-12-04T09:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private int ada;
    private int grace;
    private int system;
    private int created;
    private int updated;
    private int deactivated;

    @BeforeEach
    void setUp() {
        cleanUp();
        ada = storeUser("audit-ada@example.com", "Ada", "Lovelace", "TECHNICAL_ADMIN", true);
        grace = storeUser("audit-grace@example.com", "Grace", "Hopper", "HR", false);
        system = entry(T1, null, "FIRST_ADMINISTRATOR_CREATED", "USER", ada, null, "{\"roles\": [\"TECHNICAL_ADMIN\"]}");
        created = entry(T2, grace, "CANDIDATE_CREATED", "CANDIDATE", 7, "req-2", null);
        updated = entry(T3, grace, "CANDIDATE_UPDATED", "CANDIDATE", 7, "req-3", "{\"changed\": [\"phone\"]}");
        deactivated = entry(T4, ada, "USER_DEACTIVATED", "USER", grace, "req-4", null);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from audit_log");
        jdbcTemplate.update("delete from app_user_role where user_id in "
                + "(select id from app_user where email like 'audit-%@example.com')");
        jdbcTemplate.update("delete from app_user where email like 'audit-%@example.com'");
    }

    @Test
    void listsTheEntriesNewestFirstWithTheirActorsAndDetails() throws Exception {
        asAdministrator(get(PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.content[*].id").value(contains(deactivated, updated, created, system)))
                .andExpect(jsonPath("$.content[0].occurredAt").value("2026-12-04T09:00:00Z"))
                .andExpect(jsonPath("$.content[0].actor.id").value(ada))
                .andExpect(jsonPath("$.content[0].actor.firstName").value("Ada"))
                .andExpect(jsonPath("$.content[0].actor.lastName").value("Lovelace"))
                .andExpect(jsonPath("$.content[0].actor", not(hasKey("email"))))
                .andExpect(jsonPath("$.content[0].action").value("USER_DEACTIVATED"))
                .andExpect(jsonPath("$.content[0].entityType").value("USER"))
                .andExpect(jsonPath("$.content[0].entityId").value(grace))
                .andExpect(jsonPath("$.content[0].requestId").value("req-4"))
                .andExpect(jsonPath("$.content[0].details").value(nullValue()))
                .andExpect(jsonPath("$.content[1].details.changed").value(contains("phone")))
                .andExpect(jsonPath("$.content[3].actor").value(nullValue()))
                .andExpect(jsonPath("$.content[3].requestId").value(nullValue()))
                .andExpect(jsonPath("$.content[3].details.roles").value(contains("TECHNICAL_ADMIN")));
    }

    @Test
    void namesADeactivatedActor() throws Exception {
        asAdministrator(get(PATH + "/" + updated))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actor.firstName").value("Grace"))
                .andExpect(jsonPath("$.actor.lastName").value("Hopper"));
    }

    @Test
    void sortsOldestFirstOnRequestAndPages() throws Exception {
        asAdministrator(get(PATH).param("direction", "ASC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id").value(contains(system, created, updated, deactivated)));
        asAdministrator(get(PATH).param("size", "3").param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id").value(contains(system)))
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    void filtersByActorActionAndEntity() throws Exception {
        asAdministrator(get(PATH).param("actorUserId", String.valueOf(grace)))
                .andExpect(jsonPath("$.content[*].id").value(contains(updated, created)));
        asAdministrator(get(PATH).param("action", "CANDIDATE_UPDATED"))
                .andExpect(jsonPath("$.content[*].id").value(contains(updated)));
        asAdministrator(get(PATH).param("entityType", "USER"))
                .andExpect(jsonPath("$.content[*].id").value(contains(deactivated, system)));
        asAdministrator(get(PATH).param("entityType", "USER").param("entityId", String.valueOf(grace)))
                .andExpect(jsonPath("$.content[*].id").value(contains(deactivated)));
        asAdministrator(get(PATH).param("entityType", "CANDIDATE").param("entityId", "7")
                        .param("actorUserId", String.valueOf(ada)))
                .andExpect(jsonPath("$.totalElements").value(0));
        asAdministrator(get(PATH).param("entityType", "CANDIDATE").param("from", "2026-12-03T00:00:00Z")
                        .param("to", "2026-12-05T00:00:00Z"))
                .andExpect(jsonPath("$.content[*].id").value(contains(updated)));
    }

    @Test
    void filtersByTimeFromInclusiveToExclusive() throws Exception {
        asAdministrator(get(PATH).param("from", "2026-12-02T09:00:00Z").param("to", "2026-12-04T09:00:00Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id").value(contains(updated, created)));
        asAdministrator(get(PATH).param("from", "2026-12-03T10:00:00+01:00"))
                .andExpect(jsonPath("$.content[*].id").value(contains(deactivated, updated)));
        asAdministrator(get(PATH).param("to", "2026-12-02T09:00:00.000001Z"))
                .andExpect(jsonPath("$.content[*].id").value(contains(created, system)));
    }

    @Test
    void refusesInvalidFilters() throws Exception {
        expectInvalid(get(PATH).param("from", "2026-12-03T00:00:00Z").param("to", "2026-12-03T00:00:00Z"), "to");
        expectInvalid(get(PATH).param("entityId", "7"), "entityType");
        expectInvalid(get(PATH).param("action", "NOT_AN_ACTION"), "action");
        expectInvalid(get(PATH).param("entityType", "NOT_A_TYPE"), "entityType");
        expectInvalid(get(PATH).param("from", "yesterday"), "from");
        expectInvalid(get(PATH).param("sort", "action"), "sort");
        expectInvalid(get(PATH).param("size", "101"), "size");
        expectInvalid(get(PATH).param("actorUserId", "ada"), "actorUserId");
        expectInvalid(get(PATH).param("entityType", "USER").param("entityId", "x"), "entityId");
        expectInvalid(get(PATH + "/abc"), "id");
    }

    @Test
    void showsOneEntryOrNotFound() throws Exception {
        asAdministrator(get(PATH + "/" + system))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(system))
                .andExpect(jsonPath("$.action").value("FIRST_ADMINISTRATOR_CREATED"))
                .andExpect(jsonPath("$.actor").value(nullValue()))
                .andExpect(jsonPath("$.details.roles").value(contains("TECHNICAL_ADMIN")));
        asAdministrator(get(PATH + "/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Audit entry 999999 was not found."));
    }

    @Test
    void isForTechnicalAdministratorsOnly() throws Exception {
        for (String path : List.of(PATH, PATH + "/" + created)) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
            for (String role : List.of("HR", "INTERVIEWER", "HIRING_MANAGER")) {
                mockMvc.perform(get(path).with(user(String.valueOf(grace)).roles(role)))
                        .andExpect(status().isForbidden());
            }
        }
    }

    @Test
    void recordsNothingWhenRead() throws Exception {
        asAdministrator(get(PATH)).andExpect(status().isOk());
        asAdministrator(get(PATH + "/" + created)).andExpect(status().isOk());
        asAdministrator(get(PATH + "/999999")).andExpect(status().isNotFound());
        assertThat(jdbcTemplate.queryForObject("select count(*) from audit_log", Long.class)).isEqualTo(4L);
    }

    @Test
    void readsAPageWithItsActorsInThreeQueries() throws Exception {
        // The page, its count (not needed when every entry fits on the first page) and the actors
        assertThat(statements(get(PATH).param("size", "2"))).isEqualTo(3);
        assertThat(statements(get(PATH))).isEqualTo(2);
        assertThat(statements(get(PATH + "/" + created))).isEqualTo(2);
        assertThat(statements(get(PATH + "/" + system))).isEqualTo(1);
    }

    private long statements(MockHttpServletRequestBuilder request) throws Exception {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        asAdministrator(request).andExpect(status().isOk());
        return statistics.getPrepareStatementCount();
    }

    private void expectInvalid(MockHttpServletRequestBuilder request, String field) throws Exception {
        asAdministrator(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value(field));
    }

    private ResultActions asAdministrator(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.with(user(String.valueOf(ada)).roles("TECHNICAL_ADMIN")));
    }

    private int storeUser(String email, String firstName, String lastName, String role, boolean active) {
        Integer id = jdbcTemplate.queryForObject("""
                insert into app_user (email, first_name, last_name, password_hash, must_change_password,
                    password_changed_at, failed_login_attempts, active, version, created_at, updated_at)
                values (?, ?, ?, '{noop}unused', false, now(), 0, ?, 0, now(), now())
                returning id
                """, Integer.class, email, firstName, lastName, active);
        jdbcTemplate.update("insert into app_user_role (user_id, role) values (?, ?)", id, role);
        return id;
    }

    private int entry(Instant at, Integer actor, String action, String entityType, int entityId, String requestId,
            String details) {
        return jdbcTemplate.queryForObject("""
                insert into audit_log (occurred_at, actor_user_id, action, entity_type, entity_id, request_id, details)
                values (?, ?, ?, ?, ?, ?, cast(? as jsonb))
                returning id
                """, Integer.class, Timestamp.from(at), actor, action, entityType, entityId, requestId, details);
    }
}
