package com.lean.techgauge;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.util.stream.Stream;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * When the evaluation seed (changeset 016) is skipped, and what its rollback removes. Each test starts with the
 * changeset rolled back, changes the seeded data, applies the changeset again and undoes its own change; the changeset
 * itself may stay applied or skipped, which the next test rolls back. This class has its own database container.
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
        rollBackFromTheSeed();
        assertThat(seedChangeSet()).isNull();
        assertThat(seededRows()).isEqualTo("0 1");
    }

    @Test
    void appliesTheSeedWhenNothingChanged() throws Exception {
        update();

        assertThat(seedChangeSet()).isEqualTo("016-seed-evaluations EXECUTED");
        assertThat(seededRows()).isEqualTo("3 2");
    }

    private static final String STARTED_INTERVIEW = """
            (select i.id from interview i join candidate c on c.id = i.candidate_id
             where c.email = 'emma.clarke@example.com' and i.template_name = 'Technical Screening'
               and i.status = 'IN_PROGRESS')
            """;

    /** A change to the seeded data and the statement that undoes it. */
    static Stream<Arguments> changes() {
        return Stream.of(
                Arguments.of("a seeded interviewer is missing",
                        "update app_user set email = 'jonas.renamed@example.com' where email = 'jonas.berg@example.com'",
                        "update app_user set email = 'jonas.berg@example.com' where email = 'jonas.renamed@example.com'"),
                Arguments.of("Jonas Berg is deactivated",
                        "update app_user set active = false where email = 'jonas.berg@example.com'",
                        "update app_user set active = true where email = 'jonas.berg@example.com'"),
                Arguments.of("Priya Nair is no longer an interviewer",
                        "delete from app_user_role where role = 'INTERVIEWER' and user_id = "
                                + "(select id from app_user where email = 'priya.nair@example.com')",
                        "insert into app_user_role (user_id, role) select id, 'INTERVIEWER' from app_user "
                                + "where email = 'priya.nair@example.com'"),
                Arguments.of("a weight differs",
                        "update interview_competency set weight = 26 where competency_name = 'Database Design' "
                                + "and interview_id = " + COMPLETED_INTERVIEW,
                        "update interview_competency set weight = 25 where competency_name = 'Database Design' "
                                + "and interview_id = " + COMPLETED_INTERVIEW),
                Arguments.of("a minimum differs",
                        "update interview_competency set minimum_score = 4 where competency_name = 'Spring Framework' "
                                + "and interview_id = " + STARTED_INTERVIEW,
                        "update interview_competency set minimum_score = 3 where competency_name = 'Spring Framework' "
                                + "and interview_id = " + STARTED_INTERVIEW),
                Arguments.of("Maria Jensen's interview is no longer completed",
                        "update interview set status = 'IN_PROGRESS' where id = " + COMPLETED_INTERVIEW,
                        "update interview set status = 'COMPLETED' where id = (select i.id from interview i "
                                + "join candidate c on c.id = i.candidate_id where c.email = 'maria.jensen@example.com'"
                                + " and i.template_name = 'Technical Screening')"),
                Arguments.of("Emma Clarke's interview has another interviewer",
                        "insert into interview_interviewer (interview_id, user_id) select " + STARTED_INTERVIEW
                                + ", id from app_user where email = 'jonas.berg@example.com'",
                        "delete from interview_interviewer where interview_id = " + STARTED_INTERVIEW
                                + " and user_id = (select id from app_user where email = 'jonas.berg@example.com')"),
                Arguments.of("Emma Clarke's interview changed a minute ago",
                        "update interview set updated_at = now() - interval '1 minute' where id = " + STARTED_INTERVIEW,
                        "update interview set updated_at = scheduled_at where id = " + STARTED_INTERVIEW));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("changes")
    void skipsTheSeedWhenTheSeededDataChanged(String change, String apply, String undo) throws Exception {
        jdbcTemplate.update(apply);
        try {
            update();
        } finally {
            jdbcTemplate.update(undo);
        }

        assertThat(seedChangeSet()).isEqualTo("016-seed-evaluations MARK_RAN");
        assertThat(seededRows()).isEqualTo("0 1");
    }

    @Test
    void rollsBackOnlyTheAssignmentItMade() throws Exception {
        update();
        // As if HR had assigned Jonas Berg later, rather than the seed at the interview's creation
        jdbcTemplate.update("update interview_interviewer set assigned_at = assigned_at + interval '1 minute' "
                + "where interview_id = " + COMPLETED_INTERVIEW
                + " and user_id = (select id from app_user where email = 'jonas.berg@example.com')");
        try {
            rollBackFromTheSeed();

            assertThat(seedChangeSet()).isNull();
            assertThat(seededRows()).isEqualTo("0 2");
        } finally {
            jdbcTemplate.update("delete from interview_interviewer where interview_id = " + COMPLETED_INTERVIEW
                    + " and user_id = (select id from app_user where email = 'jonas.berg@example.com')");
        }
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

    /**
     * Rolls back changeset 016, run or skipped, with the changesets applied after it (since Step 39 the question
     * table and its seed, which refer to the evaluations).
     */
    private void rollBackFromTheSeed() throws Exception {
        int fromTheSeed = jdbcTemplate.queryForObject("""
                select count(*) from databasechangelog
                where orderexecuted >= (select orderexecuted from databasechangelog where id = '016-seed-evaluations')
                """, Integer.class);
        if (fromTheSeed > 0) {
            run(new CommandScope(RollbackCountCommandStep.COMMAND_NAME)
                    .addArgumentValue(RollbackCountCommandStep.COUNT_ARG, fromTheSeed));
        }
    }

    private void update() throws Exception {
        run(new CommandScope(UpdateCommandStep.COMMAND_NAME));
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
