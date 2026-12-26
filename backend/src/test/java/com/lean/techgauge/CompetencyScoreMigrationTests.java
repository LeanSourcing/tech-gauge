package com.lean.techgauge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.sql.Connection;
import javax.sql.DataSource;
import liquibase.changelog.ChangeLogParameters;
import liquibase.command.CommandScope;
import liquibase.command.core.RollbackCountCommandStep;
import liquibase.command.core.UpdateCommandStep;
import liquibase.command.core.helpers.DatabaseChangelogCommandStep;
import liquibase.command.core.helpers.DbUrlConnectionArgumentsCommandStep;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Migration 019, which lets competency scores have two decimals (D2): the seeded whole scores are kept, and its
 * rollback refuses to round a calculated score. Each test leaves every changeset applied. This class has its own
 * database container.
 */
@SpringBootTest(properties = {"spring.liquibase.contexts=main,seed",
        "techgauge.test.context=competency-score-migration"})
@Import(TestcontainersConfiguration.class)
class CompetencyScoreMigrationTests {

    private static final String CHANGELOG = "db/changelog/db.changelog-master.yaml";
    private static final String CONTEXTS = "main,seed";
    private static final String MIGRATION = "019-allow-calculated-competency-scores";

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void applyEveryChangeSet() throws Exception {
        jdbcTemplate.update("update evaluation_score set score = round(score) where score <> trunc(score)");
        run(new CommandScope(UpdateCommandStep.COMMAND_NAME));
        assertThat(columnType()).isEqualTo("numeric(3,2)");
    }

    @Test
    void keepsTheSeededWholeScoresWithTwoDecimals() {
        assertThat(columnType()).isEqualTo("numeric(3,2)");
        assertThat(jdbcTemplate.queryForList("select distinct score from evaluation_score order by score",
                BigDecimal.class)).containsExactly(new BigDecimal("2.00"), new BigDecimal("3.00"),
                new BigDecimal("4.00"), new BigDecimal("5.00"));
    }

    @Test
    void rollsBackToWholeScoresKeepingThem() throws Exception {
        String before = scores();

        rollBackTheMigration();

        assertThat(columnType()).isEqualTo("integer");
        assertThat(scores()).isEqualTo(before.replace(".00", ""));
    }

    @Test
    void refusesToRollBackWhileAScoreHasDecimals() {
        Long scored = jdbcTemplate.queryForObject("select min(evaluation_id) from evaluation_score", Long.class);
        jdbcTemplate.update("update evaluation_score set score = 3.50 where evaluation_id = ? and score is not null",
                scored);

        assertThatThrownBy(this::rollBackTheMigration).hasStackTraceContaining(
                "evaluation_score holds calculated scores with decimals");
        assertThat(columnType()).isEqualTo("numeric(3,2)");
        assertThat(jdbcTemplate.queryForObject("select count(*) from databasechangelog where id = ?", Integer.class,
                MIGRATION)).isOne();
    }

    private void rollBackTheMigration() throws Exception {
        int fromTheMigration = jdbcTemplate.queryForObject("""
                select count(*) from databasechangelog
                where orderexecuted >= (select orderexecuted from databasechangelog where id = ?)
                """, Integer.class, MIGRATION);
        run(new CommandScope(RollbackCountCommandStep.COMMAND_NAME)
                .addArgumentValue(RollbackCountCommandStep.COUNT_ARG, fromTheMigration));
    }

    private String columnType() {
        return jdbcTemplate.queryForObject("""
                select case when data_type = 'numeric'
                    then 'numeric(' || numeric_precision || ',' || numeric_scale || ')' else data_type end
                from information_schema.columns where table_name = 'evaluation_score' and column_name = 'score'
                """, String.class);
    }

    private String scores() {
        return jdbcTemplate.queryForObject("""
                select string_agg(evaluation_id || ':' || competency_id || '=' || coalesce(score::text, '-'), ','
                    order by evaluation_id, competency_id)
                from evaluation_score
                """, String.class);
    }

    private void run(CommandScope command) throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            Database database = DatabaseFactory.getInstance()
                    .findCorrectDatabaseImplementation(new JdbcConnection(connection));
            // Migration 023 needs the application role's name, as Spring Boot passes it
            ChangeLogParameters parameters = new ChangeLogParameters(database);
            parameters.set("appRole", TestcontainersConfiguration.APP_ROLE);
            command.addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, database)
                    .addArgumentValue(DatabaseChangelogCommandStep.CHANGELOG_PARAMETERS, parameters)
                    .addArgumentValue(UpdateCommandStep.CHANGELOG_FILE_ARG, CHANGELOG)
                    .addArgumentValue(UpdateCommandStep.CONTEXTS_ARG, CONTEXTS)
                    .execute();
        }
    }
}
