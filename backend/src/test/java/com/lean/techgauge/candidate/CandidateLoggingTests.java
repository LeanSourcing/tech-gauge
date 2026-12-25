package com.lean.techgauge.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lean.techgauge.TestcontainersConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The logging policy (Step 52, AUD U1, U2): when the database refuses a write, the log names the constraint and the
 * SQL state, never the refused values. A check constraint is the worst case: PostgreSQL's message contains the whole
 * row. The constraint is added for the test only, like {@code AuditEntries.refuseAction}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class CandidateLoggingTests {

    private static final String PHONE = "+44 7777 000111";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private CandidateTestData data;
    private Long hr;

    @BeforeEach
    void setUp() {
        data = new CandidateTestData(jdbcTemplate);
        hr = data.user("hr@example.com", "HR");
        jdbcTemplate.execute("alter table candidate add constraint ck_test_refused_phone check (phone is distinct from '"
                + PHONE + "') not valid");
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.execute("alter table candidate drop constraint if exists ck_test_refused_phone");
        data.deleteAll();
    }

    @Test
    void logsARefusedWriteByItsConstraintWithoutTheValues(CapturedOutput output) throws Exception {
        mockMvc.perform(post("/api/v1/candidates").with(csrf()).with(user(String.valueOf(hr)).roles("HR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName": "Ada Lovelace", "email": "ada.secret@example.com", "phone": "%s",
                                 "internalNotes": "Confidential note about Ada."}
                                """.formatted(PHONE)))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred."));

        assertThat(output.getAll())
                .contains("The database refused a write: SQL state 23514, constraint ck_test_refused_phone")
                .doesNotContain(PHONE, "ada.secret@example.com", "Ada Lovelace", "Confidential note", "Failing row");
        assertThat(jdbcTemplate.queryForObject("select count(*) from candidate", Integer.class)).isZero();
    }
}
