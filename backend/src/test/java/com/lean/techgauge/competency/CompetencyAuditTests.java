package com.lean.techgauge.competency;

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
import com.lean.techgauge.common.RequestId;
import com.lean.techgauge.common.TestActors;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** The technical administrator's changes to competencies are audited, by field name only (AUD-06, B2-B5). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CompetencyAuditTests {

    private static final String PATH = "/api/v1/competencies";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private CompetencyRepository repository;

    private TestActors actors;
    private AuditEntries entries;
    private String admin;

    @BeforeEach
    void setUp() {
        actors = new TestActors(jdbcTemplate);
        entries = new AuditEntries(jdbcTemplate);
        admin = actors.technicalAdministrator();
    }

    @AfterEach
    void cleanUp() {
        repository.deleteAll();
        actors.deleteAll();
    }

    @Test
    void recordsTheNewCompetencyWithItsCategory() throws Exception {
        MvcResult result = asAdmin(post(PATH), """
                {"name": "Java and JVM", "category": "BACKEND", "evaluationCriteria": "Explains garbage collection"}
                """).andExpect(status().isCreated()).andReturn();
        Long id = Long.valueOf(JsonPath.<Integer>read(result.getResponse().getContentAsString(), "$.id"));

        AuditEntries.Entry entry = entries.single();
        assertThat(entry.actorUserId()).isEqualTo(Long.valueOf(admin));
        assertThat(entry.action()).isEqualTo("COMPETENCY_CREATED");
        assertThat(entry.entityType()).isEqualTo("COMPETENCY");
        assertThat(entry.entityId()).isEqualTo(id);
        assertThat(entry.requestId()).isEqualTo(result.getResponse().getHeader(RequestId.HEADER)).isNotBlank();
        assertThat(entry.details()).isEqualTo(Map.of("category", "BACKEND"));
    }

    @Test
    void recordsEachChangeAndNothingForChangesThatChangeNothing() throws Exception {
        Long id = repository.saveAndFlush(
                new Competency("Java", null, CompetencyCategory.BACKEND, "Explains garbage collection")).getId();

        asAdmin(put(PATH + "/" + id), """
                {"name": "Java", "category": "BACKEND", "evaluationCriteria": "Explains the memory model",
                 "version": 0}
                """).andExpect(status().isOk());
        // The same values again, after trimming; a blank description is none
        asAdmin(put(PATH + "/" + id), """
                {"name": " Java ", "description": "  ", "category": "BACKEND",
                 "evaluationCriteria": " Explains the memory model ", "version": 1}
                """).andExpect(status().isOk());
        asAdmin(patch(PATH + "/" + id + "/status"), "{\"active\": false, \"version\": 1}").andExpect(status().isOk());
        asAdmin(patch(PATH + "/" + id + "/status"), "{\"active\": false, \"version\": 2}").andExpect(status().isOk());
        asAdmin(patch(PATH + "/" + id + "/status"), "{\"active\": true, \"version\": 2}").andExpect(status().isOk());
        // Refused: an outdated version
        asAdmin(put(PATH + "/" + id), """
                {"name": "Other", "category": "BACKEND", "evaluationCriteria": "Other", "version": 0}
                """).andExpect(status().isConflict());

        assertThat(entries.actions()).containsExactly("COMPETENCY_UPDATED", "COMPETENCY_STATUS_CHANGED",
                "COMPETENCY_STATUS_CHANGED");
        List<AuditEntries.Entry> all = entries.all();
        assertThat(all.get(0).details()).isEqualTo(Map.of("changed", List.of("evaluationCriteria")));
        assertThat(all.get(0).rawDetails()).doesNotContain("memory");
        assertThat(all.get(1).details()).isEqualTo(Map.of("from", true, "to", false));
        assertThat(all.get(2).details()).isEqualTo(Map.of("from", false, "to", true));
    }

    @Test
    void savesNoChangeWithoutItsAuditEntry() throws Exception {
        Long id = repository.saveAndFlush(
                new Competency("Java", null, CompetencyCategory.BACKEND, "Explains garbage collection")).getId();

        AuditEntries.refuseAction(jdbcTemplate, "COMPETENCY_STATUS_CHANGED", () ->
                asAdmin(patch(PATH + "/" + id + "/status"), "{\"active\": false, \"version\": 0}")
                        .andExpect(status().isInternalServerError()));

        assertThat(jdbcTemplate.queryForMap("select active, version from competency where id = ?", id))
                .isEqualTo(Map.of("active", true, "version", 0L));
        assertThat(entries.all()).isEmpty();
    }

    private ResultActions asAdmin(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body)
                .with(csrf()).with(user(admin).roles("TECHNICAL_ADMIN")));
    }
}
