package com.lean.techgauge.template;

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
 * The technical administrator's changes to interview templates are audited: field names, and for the competencies
 * and questions the IDs added, removed and changed, never their settings (AUD-06, B2-B5).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class InterviewTemplateAuditTests {

    private static final String PATH = "/api/v1/interview-templates";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private TemplateTestData data;
    private TestActors actors;
    private AuditEntries entries;
    private String admin;
    private Long role;
    private Long java;
    private Long spring;
    private Long gc;
    private Long beans;

    @BeforeEach
    void setUp() {
        data = new TemplateTestData(jdbcTemplate);
        actors = new TestActors(jdbcTemplate);
        entries = new AuditEntries(jdbcTemplate);
        admin = actors.technicalAdministrator();
        role = data.role("Senior Java Developer", data.seniorityLevel("SENIOR"), true);
        java = data.competency("Java", true);
        spring = data.competency("Spring", true);
        data.roleCompetency(role, java, 60, true, 3, 0);
        data.roleCompetency(role, spring, 40, false, null, 1);
        gc = data.question("Garbage collection", java, "ACTIVE");
        beans = data.question("Bean scopes", spring, "ACTIVE");
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
        actors.deleteAll();
    }

    @Test
    void recordsEachChangeOnceAndNothingForChangesThatChangeNothing() throws Exception {
        MvcResult created = perform(post(PATH), "{\"name\": \"Java interview\", \"engineeringRoleId\": %d}"
                .formatted(role), 201);
        Long id = Long.valueOf(JsonPath.<Integer>read(created.getResponse().getContentAsString(), "$.id"));
        long version = version(created);

        String update = "{\"name\": \"Java interview\", \"engineeringRoleId\": %d, \"durationMinutes\": 75, "
                + "\"version\": %d}";
        version = version(perform(put(PATH + "/" + id), update.formatted(role, version), 200));
        // The same values again: neither an entry nor a new version
        assertThat(version(perform(put(PATH + "/" + id), update.formatted(role, version), 200))).isEqualTo(version);

        String weights = competencies(competency(java, 50, true, 3), competency(spring, 50, false, null));
        version = version(perform(put(PATH + "/" + id + "/competencies"), weights.formatted(version), 200));
        // The same list again: no entry, but the version still rises, as before the audit (B5)
        long sameList = version(perform(put(PATH + "/" + id + "/competencies"), weights.formatted(version), 200));
        assertThat(sameList).isEqualTo(version + 1);
        version = sameList;

        String both = questions(question(gc, null), question(beans, null));
        String reordered = questions(question(beans, null), question(gc, null));
        String timed = questions(question(beans, 10), question(gc, null));
        version = version(perform(put(PATH + "/" + id + "/questions"), both.formatted(version), 200));
        version = version(perform(put(PATH + "/" + id + "/questions"), reordered.formatted(version), 200));
        version = version(perform(put(PATH + "/" + id + "/questions"), timed.formatted(version), 200));
        sameList = version(perform(put(PATH + "/" + id + "/questions"), timed.formatted(version), 200));
        assertThat(sameList).isEqualTo(version + 1);
        version = sameList;
        // The question's newer version replaces the one in the template
        Long newer = data.newVersion(gc);
        String upgraded = questions(question(beans, 10), "{\"questionId\": %d, \"questionVersionId\": %d}"
                .formatted(gc, newer));
        version = version(perform(put(PATH + "/" + id + "/questions"), upgraded.formatted(version), 200));
        // Refused: a question listed twice
        perform(put(PATH + "/" + id + "/questions"),
                questions(question(gc, null), question(gc, null)).formatted(version), 400);

        version = version(perform(patch(PATH + "/" + id + "/status"),
                "{\"status\": \"ARCHIVED\", \"version\": %d}".formatted(version), 200));
        perform(patch(PATH + "/" + id + "/status"), "{\"status\": \"ARCHIVED\", \"version\": %d}"
                .formatted(version), 200);

        assertThat(entries.actions()).containsExactly("TEMPLATE_CREATED", "TEMPLATE_UPDATED",
                "TEMPLATE_COMPETENCIES_CHANGED", "TEMPLATE_QUESTIONS_CHANGED", "TEMPLATE_QUESTIONS_CHANGED",
                "TEMPLATE_QUESTIONS_CHANGED", "TEMPLATE_QUESTIONS_CHANGED", "TEMPLATE_STATUS_CHANGED");
        List<AuditEntries.Entry> all = entries.all();
        assertThat(all).allSatisfy(entry -> {
            assertThat(entry.actorUserId()).isEqualTo(Long.valueOf(admin));
            assertThat(entry.entityType()).isEqualTo("INTERVIEW_TEMPLATE");
            assertThat(entry.entityId()).isEqualTo(id);
        });
        assertThat(all.get(0).details()).isEqualTo(Map.of("engineeringRoleId", role.intValue()));
        assertThat(all.get(1).details()).isEqualTo(Map.of("changed", List.of("durationMinutes")));
        assertThat(all.get(2).details()).isEqualTo(Map.of("added", List.of(), "removed", List.of(),
                "changed", ids(java, spring), "reordered", false));
        assertThat(all.get(3).details()).isEqualTo(Map.of("added", ids(gc, beans), "removed", List.of(),
                "changed", List.of(), "reordered", false));
        assertThat(all.get(4).details()).isEqualTo(Map.of("added", List.of(), "removed", List.of(),
                "changed", List.of(), "reordered", true));
        assertThat(all.get(5).details()).isEqualTo(Map.of("added", List.of(), "removed", List.of(),
                "changed", ids(beans), "reordered", false));
        assertThat(all.get(6).details()).isEqualTo(Map.of("added", List.of(), "removed", List.of(),
                "changed", ids(gc), "reordered", false));
        assertThat(all.get(7).details()).isEqualTo(Map.of("from", "DRAFT", "to", "ARCHIVED"));
    }

    @Test
    void keepsTheQuestionsWhenTheirAuditEntryCannotBeWritten() throws Exception {
        MvcResult created = perform(post(PATH), "{\"name\": \"Java interview\", \"engineeringRoleId\": %d}"
                .formatted(role), 201);
        Long id = Long.valueOf(JsonPath.<Integer>read(created.getResponse().getContentAsString(), "$.id"));
        long version = version(perform(put(PATH + "/" + id + "/questions"),
                questions(question(gc, null)).formatted(version(created)), 200));

        AuditEntries.refuseAction(jdbcTemplate, "TEMPLATE_QUESTIONS_CHANGED", () -> perform(
                put(PATH + "/" + id + "/questions"), questions(question(beans, null)).formatted(version), 500));

        assertThat(jdbcTemplate.queryForList(
                "select question_id from interview_template_question where interview_template_id = ?", Long.class, id))
                .containsExactly(gc);
        assertThat(jdbcTemplate.queryForObject("select version from interview_template where id = ?", Long.class, id))
                .isEqualTo(version);
        assertThat(entries.actions()).containsExactly("TEMPLATE_CREATED", "TEMPLATE_QUESTIONS_CHANGED");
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

    private static String questions(String... items) {
        return "{\"questions\": [" + String.join(", ", items) + "], \"version\": %d}";
    }

    private static String competency(Long competency, int weight, boolean mandatory, Integer minimumScore) {
        return "{\"competencyId\": %d, \"weight\": %d, \"mandatory\": %s%s}".formatted(competency, weight,
                mandatory, minimumScore == null ? "" : ", \"minimumScore\": " + minimumScore);
    }

    private static String question(Long question, Integer minutes) {
        return "{\"questionId\": %d%s}".formatted(question,
                minutes == null ? "" : ", \"allocatedDurationMinutes\": " + minutes);
    }

    /** As the details store them: JSON numbers, sorted. */
    private static List<Integer> ids(Long... ids) {
        return Arrays.stream(ids).map(Long::intValue).sorted().toList();
    }
}
