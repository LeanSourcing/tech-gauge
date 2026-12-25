package com.lean.techgauge.seniority;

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

/** The technical administrator's changes to seniority levels are audited, by field name only (AUD-06, B2-B5). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SeniorityLevelAuditTests {

    private static final String PATH = "/api/v1/seniority-levels";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private SeniorityLevelRepository repository;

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
    void recordsTheNewLevelWithItsCode() throws Exception {
        MvcResult result = asAdmin(post(PATH), """
                {"code": "SENIOR", "name": "Senior", "description": "Works independently", "displayOrder": 3}
                """).andExpect(status().isCreated()).andReturn();
        Long id = Long.valueOf(JsonPath.<Integer>read(result.getResponse().getContentAsString(), "$.id"));

        AuditEntries.Entry entry = entries.single();
        assertThat(entry.actorUserId()).isEqualTo(Long.valueOf(admin));
        assertThat(entry.action()).isEqualTo("SENIORITY_LEVEL_CREATED");
        assertThat(entry.entityType()).isEqualTo("SENIORITY_LEVEL");
        assertThat(entry.entityId()).isEqualTo(id);
        assertThat(entry.requestId()).isEqualTo(result.getResponse().getHeader(RequestId.HEADER)).isNotBlank();
        assertThat(entry.details()).isEqualTo(Map.of("code", "SENIOR"));
    }

    @Test
    void recordsEachChangeAndNothingForChangesThatChangeNothing() throws Exception {
        Long id = repository.saveAndFlush(new SeniorityLevel("SENIOR", "Senior", "Works independently", 3)).getId();

        asAdmin(put(PATH + "/" + id), """
                {"name": "Senior II", "description": "Works independently", "displayOrder": 4, "version": 0}
                """).andExpect(status().isOk());
        // The same values again, after trimming
        asAdmin(put(PATH + "/" + id), """
                {"name": " Senior II ", "description": " Works independently ", "displayOrder": 4, "version": 1}
                """).andExpect(status().isOk());
        asAdmin(patch(PATH + "/" + id + "/status"), "{\"active\": false, \"version\": 1}").andExpect(status().isOk());
        asAdmin(patch(PATH + "/" + id + "/status"), "{\"active\": false, \"version\": 2}").andExpect(status().isOk());
        // Refused: an outdated version
        asAdmin(put(PATH + "/" + id), """
                {"name": "Other", "displayOrder": 4, "version": 0}
                """).andExpect(status().isConflict());

        assertThat(entries.actions()).containsExactly("SENIORITY_LEVEL_UPDATED", "SENIORITY_LEVEL_STATUS_CHANGED");
        List<AuditEntries.Entry> all = entries.all();
        assertThat(all.get(0).details()).isEqualTo(Map.of("changed", List.of("name", "displayOrder")));
        assertThat(all.get(0).rawDetails()).doesNotContain("Senior II");
        assertThat(all.get(1).details()).isEqualTo(Map.of("from", true, "to", false));
    }

    @Test
    void savesNoChangeWithoutItsAuditEntry() throws Exception {
        Long id = repository.saveAndFlush(new SeniorityLevel("SENIOR", "Senior", null, 3)).getId();

        AuditEntries.refuseAction(jdbcTemplate, "SENIORITY_LEVEL_UPDATED", () -> asAdmin(put(PATH + "/" + id), """
                {"name": "Senior II", "displayOrder": 4, "version": 0}
                """).andExpect(status().isInternalServerError()));

        assertThat(jdbcTemplate.queryForMap(
                "select name, display_order, version from seniority_level where id = ?", id))
                .isEqualTo(Map.of("name", "Senior", "display_order", 3, "version", 0L));
        assertThat(entries.all()).isEmpty();
    }

    private ResultActions asAdmin(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body)
                .with(csrf()).with(user(admin).roles("TECHNICAL_ADMIN")));
    }
}
