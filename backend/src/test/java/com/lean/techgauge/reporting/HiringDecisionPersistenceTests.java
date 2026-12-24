package com.lean.techgauge.reporting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lean.techgauge.TestcontainersConfiguration;
import com.lean.techgauge.evaluation.EvaluationTestData;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** Migration 021: the database keeps one valid decision per interview (RPT H6). */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class HiringDecisionPersistenceTests {

    private static final String INSERT =
            "insert into hiring_decision (interview_id, decision, reason, decided_by) values (?, ?, ?, ?)";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private EvaluationTestData data;
    private Long interview;
    private Long hana;

    @BeforeEach
    void setUp() {
        data = new EvaluationTestData(jdbcTemplate);
        EvaluationTestData.Setup setup = data.standard();
        interview = data.interview(setup, "COMPLETED", List.of(setup.grace()));
        hana = data.user("Hana", "Lee", "HIRING_MANAGER");
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    @Test
    void keepsOneDecisionPerInterviewByAnExistingUser() {
        jdbcTemplate.update(INSERT, interview, "HIRE", "Convincing.", hana);

        assertThatThrownBy(() -> jdbcTemplate.update(INSERT, interview, "NO_HIRE", "Again.", hana))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("pk_hiring_decision");
        assertThatThrownBy(() -> jdbcTemplate.update(INSERT, Long.MAX_VALUE - 1, "HIRE", "No interview.", hana))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_hiring_decision_interview");
        assertThat(jdbcTemplate.queryForObject(
                "select decided_at between now() - interval '1 minute' and now() from hiring_decision "
                        + "where interview_id = ?", Boolean.class, interview)).isTrue();
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from pg_indexes where indexname = 'ix_hiring_decision_decided_by'",
                Integer.class)).isOne();
    }

    @Test
    void refusesAnUnknownUser() {
        assertThatThrownBy(() -> jdbcTemplate.update(INSERT, interview, "HIRE", "Nobody.", Long.MAX_VALUE - 1))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_hiring_decision_decided_by");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "MAYBE   | Unsure.  | ck_hiring_decision_decision",
        "HIRE    | '   '    | ck_hiring_decision_reason",
    })
    void refusesAnInvalidDecision(String decision, String reason, String constraint) {
        assertThatThrownBy(() -> jdbcTemplate.update(INSERT, interview, decision, reason, hana))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(constraint);
    }

    @Test
    void requiresEveryValueAndLimitsTheReason() {
        assertThatThrownBy(() -> jdbcTemplate.update(INSERT, interview, null, "Reason.", hana))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(INSERT, interview, "HIRE", null, hana))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(INSERT, interview, "HIRE", "x".repeat(4001), hana))
                .isInstanceOf(DataIntegrityViolationException.class);
        jdbcTemplate.update(INSERT, interview, "HIRE", "x".repeat(4000), hana);
    }
}
