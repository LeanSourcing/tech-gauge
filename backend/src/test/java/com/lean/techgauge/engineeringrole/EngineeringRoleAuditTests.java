package com.lean.techgauge.engineeringrole;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lean.techgauge.TestcontainersConfiguration;
import com.lean.techgauge.audit.AuditEntries;
import com.lean.techgauge.common.TestActors;
import java.util.Arrays;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * The technical administrator's changes to engineering roles are audited: field names, and for the competencies the
 * IDs added, removed and changed, never their weights or scores (AUD-06, B2-B5).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class EngineeringRoleAuditTests {

    private static final String PATH = "/api/v1/engineering-roles";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private RoleTestData data;
    private TestActors actors;
    private AuditEntries entries;
    private String admin;
    private Long senior;
    private Long java;
    private Long spring;
    private Long security;

    @BeforeEach
    void setUp() {
        data = new RoleTestData(jdbcTemplate);
        actors = new TestActors(jdbcTemplate);
        entries = new AuditEntries(jdbcTemplate);
        admin = actors.technicalAdministrator();
        senior = data.seniorityLevel("SENIOR", true);
        java = data.competency("Java", true);
        spring = data.competency("Spring", true);
        security = data.competency("Security", true);
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
        actors.deleteAll();
    }

    @Test
    void recordsEachChangeOnceAndNothingForChangesThatChangeNothing() throws Exception {
        MvcResult created = perform(post(PATH), """
                {"name": "Senior Java Developer", "seniorityLevelId": %d, "defaultDurationMinutes": 90}
                """.formatted(senior), 201);
        Long id = Long.valueOf(JsonPath.<Integer>read(created.getResponse().getContentAsString(), "$.id"));
        long version = version(created);

        String update = """
                {"name": "Senior Java Developer", "seniorityLevelId": %d, "defaultDurationMinutes": 120, "version": %d}
                """;
        version = version(perform(put(PATH + "/" + id), update.formatted(senior, version), 200));
        // The same values again: neither an entry nor a new version
        assertThat(version(perform(put(PATH + "/" + id), update.formatted(senior, version), 200))).isEqualTo(version);

        String first = competencies(item(java, 60, true, 3), item(spring, 40, false, null));
        String reordered = competencies(item(spring, 40, false, null), item(java, 60, true, 3));
        String last = competencies(item(java, 50, true, 3), item(security, 50, false, null));
        version = version(perform(put(PATH + "/" + id + "/competencies"), first.formatted(version), 200));
        version = version(perform(put(PATH + "/" + id + "/competencies"), reordered.formatted(version), 200));
        // The same list again: no entry, but the version still rises, as before the audit (B5)
        long sameList = version(perform(put(PATH + "/" + id + "/competencies"), reordered.formatted(version), 200));
        assertThat(sameList).isEqualTo(version + 1);
        version = sameList;
        version = version(perform(put(PATH + "/" + id + "/competencies"), last.formatted(version), 200));
        // Refused: the weights total more than 100
        perform(put(PATH + "/" + id + "/competencies"),
                competencies(item(java, 70, true, 3), item(spring, 50, false, null)).formatted(version), 400);
        version = version(perform(patch(PATH + "/" + id + "/status"),
                "{\"active\": true, \"version\": %d}".formatted(version), 200));
        perform(patch(PATH + "/" + id + "/status"), "{\"active\": true, \"version\": %d}".formatted(version), 200);

        assertThat(entries.actions()).containsExactly("ENGINEERING_ROLE_CREATED", "ENGINEERING_ROLE_UPDATED",
                "ROLE_COMPETENCIES_CHANGED", "ROLE_COMPETENCIES_CHANGED", "ROLE_COMPETENCIES_CHANGED",
                "ENGINEERING_ROLE_STATUS_CHANGED");
        List<AuditEntries.Entry> all = entries.all();
        assertThat(all).allSatisfy(entry -> {
            assertThat(entry.actorUserId()).isEqualTo(Long.valueOf(admin));
            assertThat(entry.entityType()).isEqualTo("ENGINEERING_ROLE");
            assertThat(entry.entityId()).isEqualTo(id);
        });
        assertThat(all.get(0).details()).isEqualTo(Map.of("seniorityLevelId", senior.intValue()));
        assertThat(all.get(1).details()).isEqualTo(Map.of("changed", List.of("defaultDurationMinutes")));
        assertThat(all.get(2).details()).isEqualTo(Map.of("added", ids(java, spring), "removed", List.of(),
                "changed", List.of(), "reordered", false));
        assertThat(all.get(3).details()).isEqualTo(Map.of("added", List.of(), "removed", List.of(),
                "changed", List.of(), "reordered", true));
        assertThat(all.get(4).details()).isEqualTo(Map.of("added", ids(security), "removed", ids(spring),
                "changed", ids(java), "reordered", false));
        assertThat(all.get(4).rawDetails()).doesNotContain("weight", "50", "minimumScore");
        assertThat(all.get(5).details()).isEqualTo(Map.of("from", false, "to", true));
    }

    @Test
    void savesNoCompetenciesWithoutTheirAuditEntry() throws Exception {
        MvcResult created = perform(post(PATH), """
                {"name": "Senior Java Developer", "seniorityLevelId": %d, "defaultDurationMinutes": 90}
                """.formatted(senior), 201);
        Long id = Long.valueOf(JsonPath.<Integer>read(created.getResponse().getContentAsString(), "$.id"));
        long version = version(created);

        AuditEntries.refuseAction(jdbcTemplate, "ROLE_COMPETENCIES_CHANGED", () -> perform(
                put(PATH + "/" + id + "/competencies"),
                competencies(item(java, 60, true, 3), item(spring, 40, false, null)).formatted(version), 500));

        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from engineering_role_competency where engineering_role_id = ?", Integer.class, id))
                .isZero();
        assertThat(jdbcTemplate.queryForObject("select version from engineering_role where id = ?", Long.class, id))
                .isEqualTo(version);
        assertThat(entries.actions()).containsExactly("ENGINEERING_ROLE_CREATED");
    }

    private MvcResult perform(MockHttpServletRequestBuilder request, String body, int expectedStatus)
            throws Exception {
        return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body)
                        .with(csrf()).with(user(admin).roles("TECHNICAL_ADMIN")))
                .andExpect(status().is(expectedStatus))
                .andReturn();
    }

    private static long version(MvcResult result) throws Exception {
        return JsonPath.<Integer>read(result.getResponse().getContentAsString(), "$.version");
    }

    private static String competencies(String... items) {
        return "{\"competencies\": [" + String.join(", ", items) + "], \"version\": %d}";
    }

    private static String item(Long competency, int weight, boolean mandatory, Integer minimumScore) {
        return "{\"competencyId\": %d, \"weight\": %d, \"mandatory\": %s%s}".formatted(competency, weight, mandatory,
                minimumScore == null ? "" : ", \"minimumScore\": " + minimumScore);
    }

    /** As the details store them: JSON numbers, sorted. */
    private static List<Integer> ids(Long... ids) {
        return Arrays.stream(ids).map(Long::intValue).sorted().toList();
    }
}
