package com.lean.techgauge;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import javax.sql.DataSource;
import liquibase.command.CommandScope;
import liquibase.command.core.RollbackCountCommandStep;
import liquibase.command.core.UpdateCommandStep;
import liquibase.command.core.helpers.DbUrlConnectionArgumentsCommandStep;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * When the evaluation seed (changeset 016) is skipped. Each test rolls the changeset back, changes the seeded data and
 * applies it again; the data is restored afterwards. This class has its own database container.
 */
@SpringBootTest(properties = {"spring.liquibase.contexts=main,seed", "techgauge.test.context=evaluation-seed"})
@Import(TestcontainersConfiguration.class)
class EvaluationSeedPreconditionTests {

    private static final String CHANGELOG = "db/changelog/db.changelog-master.yaml";
    private static final String CONTEXTS = "main,seed";
    private static final String COMPLETED_INTERVIEW = """
            (select i.id from interview i join candidate c on c.id = i.candidate_id
             where c.email = 'maria.jensen@example.com' and i.template_name = 'Technical Screening'
               and i.status = 'COMPLETED')
            """;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void rollBackTheEvaluationSeed() throws Exception {
        // Rolls back changeset 016, run or skipped, with the changesets applied after it
        int fromTheSeed = jdbcTemplate.queryForObject("""
                select count(*) from databasechangelog
                where orderexecuted >= (select orderexecuted from databasechangelog where id = '016-seed-evaluations')
                """, Integer.class);
        if (fromTheSeed > 0) {
            run(new CommandScope(RollbackCountCommandStep.COMMAND_NAME)
                    .addArgumentValue(RollbackCountCommandStep.COUNT_ARG, fromTheSeed));
        }
        assertThat(seedChangeSet()).isNull();
        assertThat(seededRows()).isEqualTo("0 1");
    }

    @Test
    void appliesTheSeedWhenNothingChanged() throws Exception {
        update();

        assertThat(seedChangeSet()).isEqualTo("016-seed-evaluations EXECUTED");
        assertThat(seededRows()).isEqualTo("3 2");
    }

    @Test
    void skipsTheSeedWhenTheCompletedInterviewHasAnotherInterviewer() throws Exception {
        jdbcTemplate.update("insert into interview_interviewer (interview_id, user_id) select " + COMPLETED_INTERVIEW
                + ", id from app_user where email = 'priya.nair@example.com'");
        try {
            update();
        } finally {
            jdbcTemplate.update("delete from interview_interviewer where interview_id = " + COMPLETED_INTERVIEW
                    + " and user_id = (select id from app_user where email = 'priya.nair@example.com')");
        }

        assertThat(seedChangeSet()).isEqualTo("016-seed-evaluations MARK_RAN");
        assertThat(seededRows()).isEqualTo("0 1");
    }

    @Test
    void skipsTheSeedWhenAnInterviewAlreadyHasAnEvaluation() throws Exception {
        jdbcTemplate.update("""
                insert into evaluation (interview_id, interviewer_user_id, status, version, created_at, updated_at)
                select %s, id, 'DRAFT', 0, now(), now() from app_user where email = 'sofia.marin@example.com'
                """.formatted(COMPLETED_INTERVIEW));
        try {
            update();
        } finally {
            jdbcTemplate.update("delete from evaluation where interview_id = " + COMPLETED_INTERVIEW);
        }

        assertThat(seedChangeSet()).isEqualTo("016-seed-evaluations MARK_RAN");
        assertThat(seededRows()).isEqualTo("0 1");
    }

    @Test
    void skipsTheSeedWhenTheInterviewInProgressWasCompleted() throws Exception {
        String started = """
                (select i.id from interview i join candidate c on c.id = i.candidate_id
                 where c.email = 'emma.clarke@example.com' and i.template_name = 'Technical Screening')
                """;
        jdbcTemplate.update("update interview set status = 'COMPLETED' where id = " + started);
        try {
            update();
        } finally {
            jdbcTemplate.update("update interview set status = 'IN_PROGRESS' where id = " + started);
        }

        assertThat(seedChangeSet()).isEqualTo("016-seed-evaluations MARK_RAN");
        assertThat(seededRows()).isEqualTo("0 1");
    }

    private void update() throws Exception {
        run(new CommandScope(UpdateCommandStep.COMMAND_NAME));
    }

    private void run(CommandScope command) throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            Database database = DatabaseFactory.getInstance()
                    .findCorrectDatabaseImplementation(new JdbcConnection(connection));
            command.addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, database)
                    .addArgumentValue(UpdateCommandStep.CHANGELOG_FILE_ARG, CHANGELOG)
                    .addArgumentValue(UpdateCommandStep.CONTEXTS_ARG, CONTEXTS)
                    .execute();
        }
    }

    /** How the seed changeset was applied, or null when it is not. */
    private String seedChangeSet() {
        return jdbcTemplate.query(
                "select id || ' ' || exectype from databasechangelog where id = '016-seed-evaluations'",
                rs -> rs.next() ? rs.getString(1) : null);
    }

    /** The evaluations, and the interviewers of Maria Jensen's completed interview. */
    private String seededRows() {
        return jdbcTemplate.queryForObject("""
                select (select count(*) from evaluation) || ' '
                    || (select count(*) from interview_interviewer where interview_id = %s)
                """.formatted(COMPLETED_INTERVIEW), String.class);
    }
}
