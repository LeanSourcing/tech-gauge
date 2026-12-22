package com.lean.techgauge;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Starts from an empty database, applies every migration, rolls it back and applies it again. */
@SpringBootTest(properties = "spring.liquibase.test-rollback-on-update=true")
@Import(TestcontainersConfiguration.class)
class BackendApplicationTests {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void migratesAnEmptyDatabase() {
        assertThat(jdbcTemplate.queryForList("select id from databasechangelog", String.class))
                .contains("001-create-seniority-level-table", "001-add-seniority-level-checks");
        assertThat(jdbcTemplate.queryForObject("select count(*) from seniority_level", Long.class)).isZero();
    }

    @Test
    void doesNotApplyTheDevelopmentDataWithoutTheSeedContext() {
        assertThat(jdbcTemplate.queryForList("select id from databasechangelog", String.class))
                .contains("006-create-refresh-token-table", "013-create-interview-table")
                .doesNotContain("007-seed-development-data", "008-seed-question-bank", "010-seed-interview-templates",
                        "012-seed-candidates", "014-seed-interviews");
        for (String table : List.of("competency", "engineering_role", "question", "interview_template", "candidate",
                "interview")) {
            assertThat(jdbcTemplate.queryForObject("select count(*) from " + table, Long.class)).as(table).isZero();
        }
        // The first administrator may be created from the environment; the seeded users have example addresses
        assertThat(jdbcTemplate.queryForObject("select count(*) from app_user where email like '%@example.com'",
                Long.class)).isZero();
    }

}
