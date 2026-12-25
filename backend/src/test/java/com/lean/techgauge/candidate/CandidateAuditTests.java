package com.lean.techgauge.candidate;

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

/** HR's changes to candidates and applications are audited, without personal data (AUD A4, A6, A7). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CandidateAuditTests {

    private static final String PATH = "/api/v1/candidates";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private CandidateTestData data;
    private AuditEntries entries;
    private Long developer;
    private Long architect;
    private Long hr;

    @BeforeEach
    void setUp() {
        data = new CandidateTestData(jdbcTemplate);
        entries = new AuditEntries(jdbcTemplate);
        Long senior = data.seniorityLevel("SENIOR");
        developer = data.role("Senior Software Developer", senior, true);
        architect = data.role("Software Architect", senior, true);
        hr = data.user("hr@example.com", "HR");
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    @Test
    void recordsTheNewCandidateByHrWithTheRequest() throws Exception {
        MvcResult result = perform(post(PATH), """
                {"fullName": "Ada Lovelace", "email": "ada@example.com", "phone": "+44 1234",
                 "internalNotes": "Prefers mornings."}
                """).andExpect(status().isCreated()).andReturn();
        Long id = idOf(result);

        AuditEntries.Entry entry = entries.single();
        assertThat(entry.actorUserId()).isEqualTo(hr);
        assertThat(entry.action()).isEqualTo("CANDIDATE_CREATED");
        assertThat(entry.entityType()).isEqualTo("CANDIDATE");
        assertThat(entry.entityId()).isEqualTo(id);
        assertThat(entry.requestId()).isEqualTo(result.getResponse().getHeader(RequestId.HEADER)).isNotBlank();
        assertThat(entry.rawDetails()).isNull();
    }

    @Test
    void namesTheChangedFieldsButKeepsNoneOfTheirValues() throws Exception {
        Long id = data.candidate("Ada Lovelace", "ada@example.com");

        perform(put(PATH + "/" + id), """
                {"fullName": "Ada King", "email": "ADA.KING@example.com", "phone": "+44 1234",
                 "internalNotes": "Prefers mornings.", "version": 0}
                """).andExpect(status().isOk());

        AuditEntries.Entry entry = entries.single();
        assertThat(entry.action()).isEqualTo("CANDIDATE_UPDATED");
        assertThat(entry.entityId()).isEqualTo(id);
        assertThat(entry.details())
                .isEqualTo(Map.of("changed", List.of("fullName", "email", "phone", "internalNotes")));
        assertThat(entry.rawDetails()).doesNotContainIgnoringCase("ada").doesNotContain("1234", "mornings");
    }

    @Test
    void recordsNoUpdateThatChangesNothing() throws Exception {
        Long id = data.candidate("Ada Lovelace", "ada@example.com");

        // The email is stored in lowercase and the name trimmed: the same values
        perform(put(PATH + "/" + id), """
                {"fullName": " Ada Lovelace ", "email": "ADA@example.com", "version": 0}
                """).andExpect(status().isOk());

        assertThat(entries.all()).isEmpty();
    }

    @Test
    void recordsNothingForARefusedChange() throws Exception {
        Long id = data.candidate("Ada Lovelace", "ada@example.com");
        data.candidate("Grace Hopper", "grace@example.com");

        perform(put(PATH + "/" + id), "{\"fullName\": \"Ada\", \"email\": \"ada@example.com\", \"version\": 5}")
                .andExpect(status().isConflict());
        perform(put(PATH + "/" + id), "{\"fullName\": \"Ada\", \"email\": \"grace@example.com\", \"version\": 0}")
                .andExpect(status().isConflict());
        perform(post(PATH), "{\"fullName\": \"\", \"email\": \"x@example.com\"}").andExpect(status().isBadRequest());

        assertThat(entries.all()).isEmpty();
    }

    @Test
    void savesNoChangeWithoutItsAuditEntry() throws Exception {
        // An actor the audit log cannot refer to: the entry fails, and the candidate with it (AUD A3)
        mockMvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\": \"Ada Lovelace\", \"email\": \"ada@example.com\"}")
                        .with(csrf()).with(user(String.valueOf(Long.MAX_VALUE - 1)).roles("HR")))
                .andExpect(status().is5xxServerError());

        assertThat(jdbcTemplate.queryForObject("select count(*) from candidate", Integer.class)).isZero();
        assertThat(entries.all()).isEmpty();
    }

    @Test
    void recordsEachChangeToAnApplication() throws Exception {
        Long id = data.candidate("Ada Lovelace", "ada@example.com");

        Long application = JsonPath.<Integer>read(perform(post(PATH + "/" + id + "/applications"),
                "{\"engineeringRoleId\": %d, \"version\": 0}".formatted(developer))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(),
                "$.applications[0].id").longValue();
        perform(put(PATH + "/" + id + "/applications/" + application), """
                {"engineeringRoleId": %d, "recruitmentReference": "REQ-7", "appliedOn": "2026-12-01", "version": 1}
                """.formatted(architect)).andExpect(status().isOk());
        perform(patch(PATH + "/" + id + "/applications/" + application + "/status"),
                "{\"status\": \"IN_PROCESS\", \"version\": 2}").andExpect(status().isOk());
        // The same status again changes nothing
        perform(patch(PATH + "/" + id + "/applications/" + application + "/status"),
                "{\"status\": \"IN_PROCESS\", \"version\": 3}").andExpect(status().isOk());

        List<AuditEntries.Entry> all = entries.all();
        assertThat(all).extracting(AuditEntries.Entry::action)
                .containsExactly("APPLICATION_ADDED", "APPLICATION_UPDATED", "APPLICATION_STATUS_CHANGED");
        assertThat(all).allSatisfy(entry -> {
            assertThat(entry.entityType()).isEqualTo("CANDIDATE_APPLICATION");
            assertThat(entry.entityId()).isEqualTo(application);
            assertThat(entry.actorUserId()).isEqualTo(hr);
        });
        assertThat(all.get(0).details()).isEqualTo(Map.of("candidateId", id.intValue(),
                "engineeringRoleId", developer.intValue()));
        assertThat(all.get(1).details()).isEqualTo(Map.of("candidateId", id.intValue(),
                "changed", List.of("engineeringRoleId", "recruitmentReference", "appliedOn")));
        assertThat(all.get(1).rawDetails()).doesNotContain("REQ-7", "2026-12-01");
        assertThat(all.get(2).details()).isEqualTo(Map.of("candidateId", id.intValue(),
                "from", "NEW", "to", "IN_PROCESS"));
    }

    @Test
    void recordsTheSecondApplicationWithItsOwnId() throws Exception {
        Long id = data.candidate("Ada Lovelace", "ada@example.com");
        Long first = data.application(id, developer, "IN_PROCESS");
        jdbcTemplate.update("update candidate set version = 1 where id = ?", id);

        String response = perform(post(PATH + "/" + id + "/applications"),
                "{\"engineeringRoleId\": %d, \"version\": 1}".formatted(architect))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        Long second = JsonPath.<List<Integer>>read(response, "$.applications[*].id").stream()
                .map(Integer::longValue).filter(application -> !application.equals(first)).findFirst().orElseThrow();
        assertThat(entries.single().entityId()).isEqualTo(second);
    }

    private org.springframework.test.web.servlet.ResultActions perform(MockHttpServletRequestBuilder request,
            String body) throws Exception {
        return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body)
                .with(csrf()).with(user(String.valueOf(hr)).roles("HR")));
    }

    private static Long idOf(MvcResult result) throws Exception {
        return JsonPath.<Integer>read(result.getResponse().getContentAsString(), "$.id").longValue();
    }
}
