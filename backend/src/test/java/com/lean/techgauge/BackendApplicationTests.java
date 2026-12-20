package com.lean.techgauge;

import static org.assertj.core.api.Assertions.assertThat;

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
                .contains("006-create-refresh-token-table")
                .doesNotContain("007-seed-development-data");
        assertThat(jdbcTemplate.queryForObject("select count(*) from competency", Long.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("select count(*) from engineering_role", Long.class)).isZero();
    }

}
