package com.lean.techgauge.questionbank;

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
import java.util.LinkedHashMap;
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
import tools.jackson.databind.json.JsonMapper;

/**
 * The technical administrator's changes to questions and their versions are audited; neither the question's text,
 * expected answer or rubric nor any other value is stored in the entries (AUD-06, B2-B5).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class QuestionAuditTests {

    private static final String PATH = "/api/v1/questions";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private QuestionTestData data;
    private TestActors actors;
    private AuditEntries entries;
    private String admin;
    private Long mid;
    private Long senior;
    private Long competency;

    @BeforeEach
    void setUp() {
        data = new QuestionTestData(jdbcTemplate);
        actors = new TestActors(jdbcTemplate);
        entries = new AuditEntries(jdbcTemplate);
        admin = actors.technicalAdministrator();
        mid = data.seniorityLevel("MID", 2, true);
        senior = data.seniorityLevel("SENIOR", 3, true);
        competency = data.competency("Java and JVM", true);
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
        actors.deleteAll();
    }

    @Test
    void recordsEachChangeOnceAndNothingForChangesThatChangeNothing() throws Exception {
        Map<String, Object> body = metadata(List.of(senior, mid), List.of("jvm"));
        body.put("content", content("How does G1 work?"));
        MvcResult created = perform(post(PATH), body, 201);
        Long id = Long.valueOf(JsonPath.<Integer>read(created.getResponse().getContentAsString(), "$.id"));
        long version = version(created);

        Map<String, Object> update = metadata(List.of(senior, mid), List.of("jvm", "gc"));
        update.put("version", version);
        version = version(perform(put(PATH + "/" + id), update, 200));
        // The same values again: the levels in another order, the tags in another case
        Map<String, Object> same = metadata(List.of(mid, senior), List.of("GC", "JVM"));
        same.put("version", version);
        // Neither an entry nor a new version
        assertThat(version(perform(put(PATH + "/" + id), same, 200))).isEqualTo(version);

        MvcResult newVersion = perform(post(PATH + "/" + id + "/versions"),
                Map.of("content", content("How does ZGC work?"), "version", version), 201);
        version = version(newVersion);
        Long versionId = Long.valueOf(
                JsonPath.<Integer>read(newVersion.getResponse().getContentAsString(), "$.currentVersion.id"));

        version = version(perform(patch(PATH + "/" + id + "/status"),
                Map.of("status", "ACTIVE", "version", version), 200));
        perform(patch(PATH + "/" + id + "/status"), Map.of("status", "ACTIVE", "version", version), 200);
        // Refused: an active question cannot become a draft again
        perform(patch(PATH + "/" + id + "/status"), Map.of("status", "DRAFT", "version", version), 409);

        assertThat(entries.actions()).containsExactly("QUESTION_CREATED", "QUESTION_UPDATED",
                "QUESTION_VERSION_CREATED", "QUESTION_STATUS_CHANGED");
        List<AuditEntries.Entry> all = entries.all();
        assertThat(all).allSatisfy(entry -> {
            assertThat(entry.actorUserId()).isEqualTo(Long.valueOf(admin));
            assertThat(entry.entityType()).isEqualTo("QUESTION");
            assertThat(entry.entityId()).isEqualTo(id);
            assertThat(entry.rawDetails()).doesNotContain("G1", "ZGC", "Regions", "basics", "jvm", "gc");
        });
        assertThat(all.get(0).details()).isEqualTo(Map.of("competencyId", competency.intValue(),
                "seniorityLevelIds", List.of(mid.intValue(), senior.intValue()), "type", "THEORETICAL",
                "versionNumber", 1));
        assertThat(all.get(1).details()).isEqualTo(Map.of("changed", List.of("tags")));
        assertThat(all.get(2).details()).isEqualTo(Map.of("versionNumber", 2, "questionVersionId",
                versionId.intValue()));
        assertThat(all.get(3).details()).isEqualTo(Map.of("from", "DRAFT", "to", "ACTIVE"));
    }

    @Test
    void savesNoNewVersionWithoutItsAuditEntry() throws Exception {
        Map<String, Object> body = metadata(List.of(senior), List.of());
        body.put("content", content("How does G1 work?"));
        MvcResult created = perform(post(PATH), body, 201);
        Long id = Long.valueOf(JsonPath.<Integer>read(created.getResponse().getContentAsString(), "$.id"));
        long version = version(created);

        AuditEntries.refuseAction(jdbcTemplate, "QUESTION_VERSION_CREATED", () -> perform(
                post(PATH + "/" + id + "/versions"), Map.of("content", content("Changed"), "version", version), 500));

        assertThat(jdbcTemplate.queryForObject("select current_version_number from question where id = ?",
                Integer.class, id)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("select count(*) from question_version where question_id = ?",
                Integer.class, id)).isEqualTo(1);
        assertThat(entries.actions()).containsExactly("QUESTION_CREATED");
    }

    private MvcResult perform(MockHttpServletRequestBuilder request, Map<String, Object> body, int expectedStatus)
            throws Exception {
        return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsString(body))
                        .with(csrf()).with(user(admin).roles("TECHNICAL_ADMIN")))
                .andExpect(status().is(expectedStatus))
                .andReturn();
    }

    private static long version(MvcResult result) throws Exception {
        return JsonPath.<Integer>read(result.getResponse().getContentAsString(), "$.version");
    }

    private Map<String, Object> metadata(List<Long> levels, List<String> tags) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", "Garbage collection");
        body.put("competencyId", competency);
        body.put("type", "THEORETICAL");
        body.put("difficulty", "ADVANCED");
        body.put("estimatedDurationMinutes", 15);
        body.put("seniorityLevelIds", levels);
        body.put("tags", tags);
        return body;
    }

    private static Map<String, Object> content(String questionText) {
        return Map.of("questionText", questionText, "expectedAnswer", "Regions and concurrent marking.",
                "rubric", Map.of("score1", "No idea.", "score2", "Vague answer.", "score3", "Knows the basics.",
                        "score4", "Knows the details.", "score5", "Explains trade-offs."));
    }
}
