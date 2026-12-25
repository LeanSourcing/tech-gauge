package com.lean.techgauge.interview;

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
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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

/** HR's changes to interviews and their assignments are audited (AUD A6, A7). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class InterviewAuditTests {

    private static final String PATH = "/api/v1/interviews";
    private static final String FUTURE = Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS)
            .toString();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private InterviewTestData data;
    private InterviewTestData.Setup setup;
    private AuditEntries entries;
    private Long hr;
    private Long alan;

    @BeforeEach
    void setUp() {
        data = new InterviewTestData(jdbcTemplate);
        setup = data.standard();
        entries = new AuditEntries(jdbcTemplate);
        hr = data.user("Linus", "Hr", true, "HR");
        alan = data.user("Alan", "Turing", true, "INTERVIEWER");
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    @Test
    void recordsTheNewInterviewWithItsApplicationTemplateAndInterviewers() throws Exception {
        MvcResult result = create(List.of(alan, setup.interviewer()));
        Long id = JsonPath.<Integer>read(result.getResponse().getContentAsString(), "$.id").longValue();

        AuditEntries.Entry entry = entries.single();
        assertThat(entry.actorUserId()).isEqualTo(hr);
        assertThat(entry.action()).isEqualTo("INTERVIEW_CREATED");
        assertThat(entry.entityType()).isEqualTo("INTERVIEW");
        assertThat(entry.entityId()).isEqualTo(id);
        assertThat(entry.requestId()).isEqualTo(result.getResponse().getHeader(RequestId.HEADER));
        assertThat(entry.details()).isEqualTo(Map.of(
                "candidateApplicationId", setup.application().intValue(),
                "interviewTemplateId", setup.template().intValue(),
                "interviewerIds", List.of(setup.interviewer().intValue(), alan.intValue()).stream().sorted().toList()));
    }

    @Test
    void recordsEachChangeOnceAndNothingForChangesThatChangeNothing() throws Exception {
        Long id = idOf(create(List.of(setup.interviewer())));
        Long hana = data.user("Hana", "Lee", true, "HIRING_MANAGER");

        hr(put(PATH + "/" + id), "{\"scheduledAt\": \"%s\", \"durationMinutes\": 75, \"version\": 0}"
                .formatted(FUTURE)).andExpect(status().isOk());
        // The same time with nanoseconds, which the database does not keep, is no change
        hr(put(PATH + "/" + id), "{\"scheduledAt\": \"%s\", \"durationMinutes\": 75, \"version\": 1}"
                .formatted(FUTURE.replace("Z", ".000000400Z"))).andExpect(status().isOk());
        hr(put(PATH + "/" + id + "/interviewers"), "{\"interviewerIds\": [%d], \"version\": 1}".formatted(alan))
                .andExpect(status().isOk());
        hr(put(PATH + "/" + id + "/interviewers"), "{\"interviewerIds\": [%d], \"version\": 2}".formatted(alan))
                .andExpect(status().isOk());
        hr(put(PATH + "/" + id + "/hiring-managers"), "{\"hiringManagerIds\": [%d], \"version\": 2}".formatted(hana))
                .andExpect(status().isOk());
        hr(put(PATH + "/" + id + "/hiring-managers"), "{\"hiringManagerIds\": [%d], \"version\": 3}".formatted(hana))
                .andExpect(status().isOk());
        hr(patch(PATH + "/" + id + "/status"), "{\"status\": \"SCHEDULED\", \"version\": 3}")
                .andExpect(status().isOk());
        hr(patch(PATH + "/" + id + "/status"), "{\"status\": \"SCHEDULED\", \"version\": 4}")
                .andExpect(status().isOk());

        List<AuditEntries.Entry> all = entries.all();
        assertThat(all).extracting(AuditEntries.Entry::action).containsExactly("INTERVIEW_CREATED",
                "INTERVIEW_UPDATED", "INTERVIEWERS_CHANGED", "HIRING_MANAGERS_CHANGED", "INTERVIEW_STATUS_CHANGED");
        assertThat(all).allSatisfy(entry -> {
            assertThat(entry.entityId()).isEqualTo(id);
            assertThat(entry.actorUserId()).isEqualTo(hr);
        });
        assertThat(all.get(1).details()).isEqualTo(Map.of("changed", List.of("scheduledAt", "durationMinutes")));
        assertThat(all.get(1).rawDetails()).doesNotContain(FUTURE.substring(0, 10));
        assertThat(all.get(2).details()).isEqualTo(Map.of("added", List.of(alan.intValue()),
                "removed", List.of(setup.interviewer().intValue())));
        assertThat(all.get(3).details()).isEqualTo(Map.of("added", List.of(hana.intValue()), "removed", List.of()));
        assertThat(all.get(4).details()).isEqualTo(Map.of("from", "DRAFT", "to", "SCHEDULED"));
    }

    @Test
    void keepsNoInterviewWhenItsAuditEntryCannotBeWritten() throws Exception {
        AuditEntries.refuseAction(jdbcTemplate, "INTERVIEW_CREATED", () -> hr(post(PATH), """
                {"candidateApplicationId": %d, "interviewTemplateId": %d, "interviewerIds": []}
                """.formatted(setup.application(), setup.template())).andExpect(status().isInternalServerError()));

        // The interview, its copy of the template and the entry are one transaction (AUD A3)
        assertThat(jdbcTemplate.queryForObject("select count(*) from interview", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("select count(*) from interview_question", Integer.class)).isZero();
        assertThat(entries.all()).isEmpty();
    }

    @Test
    void recordsNothingForARefusedChange() throws Exception {
        Long id = idOf(create(List.of()));
        entries.deleteAll();

        hr(put(PATH + "/" + id + "/interviewers"), "{\"interviewerIds\": [%d], \"version\": 9}".formatted(alan))
                .andExpect(status().isConflict());
        // A draft without a time cannot be scheduled
        hr(patch(PATH + "/" + id + "/status"), "{\"status\": \"SCHEDULED\", \"version\": 0}")
                .andExpect(status().isConflict());
        hr(put(PATH + "/" + id + "/hiring-managers"), "{\"hiringManagerIds\": [%d], \"version\": 0}".formatted(alan))
                .andExpect(status().isBadRequest());

        assertThat(entries.all()).isEmpty();
    }

    private MvcResult create(List<Long> interviewers) throws Exception {
        return hr(post(PATH), """
                {"candidateApplicationId": %d, "interviewTemplateId": %d, "interviewerIds": %s}
                """.formatted(setup.application(), setup.template(), interviewers))
                .andExpect(status().isCreated()).andReturn();
    }

    private static Long idOf(MvcResult result) throws Exception {
        return JsonPath.<Integer>read(result.getResponse().getContentAsString(), "$.id").longValue();
    }

    private ResultActions hr(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body)
                .with(csrf()).with(user(String.valueOf(hr)).roles("HR")));
    }
}
