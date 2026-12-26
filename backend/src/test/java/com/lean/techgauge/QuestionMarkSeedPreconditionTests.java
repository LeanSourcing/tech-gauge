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
 * When the question mark seed (changeset 018) is skipped, and what its rollback removes. Each test starts with the
 * changeset rolled back, changes the seeded data, applies the changeset again and undoes its own change; the changeset
 * itself may stay applied or skipped, which the next test rolls back. This class has its own database container.
 */
@SpringBootTest(properties = {"spring.liquibase.contexts=main,seed", "techgauge.test.context=question-mark-seed"})
@Import(TestcontainersConfiguration.class)
class QuestionMarkSeedPreconditionTests {

    private static final String CHANGELOG = "db/changelog/db.changelog-master.yaml";
    private static final String CONTEXTS = "main,seed";
    private static final String SEED = "018-seed-evaluation-questions";
    private static final String COMPLETED_INTERVIEW = """
            (select i.id from interview i join candidate c on c.id = i.candidate_id
             where c.email = 'maria.jensen@example.com' and i.template_name = 'Technical Screening'
               and i.status = 'COMPLETED')
            """;
    private static final String STARTED_INTERVIEW = """
            (select i.id from interview i join candidate c on c.id = i.candidate_id
             where c.email = 'emma.clarke@example.com' and i.template_name = 'Technical Screening'
               and i.status = 'IN_PROGRESS')
            """;
    private static final String NAIRS_DRAFT = """
            (select e.id from evaluation e join app_user u on u.id = e.interviewer_user_id
             where u.email = 'priya.nair@example.com')
            """;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void rollBackTheQuestionMarkSeed() throws Exception {
        // Rolls back changeset 018, run or skipped, with the changesets applied after it
        int fromTheSeed = fromTheSeed();
        if (fromTheSeed > 0) {
            run(new CommandScope(RollbackCountCommandStep.COMMAND_NAME)
                    .addArgumentValue(RollbackCountCommandStep.COUNT_ARG, fromTheSeed));
        }
        assertThat(seedChangeSet()).isNull();
        assertThat(marks()).isZero();
    }

    @Test
    void appliesTheSeedWhenNothingChangedAndKeepsTheEvaluations() throws Exception {
        String evaluations = evaluations();

        update();

        assertThat(seedChangeSet()).isEqualTo(SEED + " EXECUTED");
        assertThat(marks()).isEqualTo(7);
        // Seed data, not an edit: versions and times stay
        assertThat(evaluations()).isEqualTo(evaluations);
    }

    /** A change to the seeded data and the statement that undoes it. */
    static Stream<Arguments> changes() {
        return Stream.of(
                Arguments.of("a seeded interviewer is missing",
                        "update app_user set email = 'priya.renamed@example.com' "
                                + "where email = 'priya.nair@example.com'",
                        "update app_user set email = 'priya.nair@example.com' "
                                + "where email = 'priya.renamed@example.com'"),
                Arguments.of("Priya Nair's draft was submitted",
                        "update evaluation set status = 'SUBMITTED', submitted_at = now(), recommendation = 'YES' "
                                + "where id = " + NAIRS_DRAFT,
                        "update evaluation set status = 'DRAFT', submitted_at = null, recommendation = null "
                                + "where id = " + NAIRS_DRAFT),
                Arguments.of("a question of the completed interview has another title",
                        "update interview_question set title = 'Renamed' where display_order = 2 and interview_id = "
                                + COMPLETED_INTERVIEW,
                        "update interview_question set title = 'Finding and fixing an N+1 query' "
                                + "where display_order = 2 and interview_id = " + COMPLETED_INTERVIEW),
                Arguments.of("the interview in progress already has a question mark",
                        "insert into evaluation_question (evaluation_id, interview_id, question_id, not_asked) "
                                + "select " + NAIRS_DRAFT + ", q.interview_id, q.question_id, true "
                                + "from interview_question q where q.display_order = 1 and q.interview_id = "
                                + STARTED_INTERVIEW,
                        "delete from evaluation_question where interview_id = " + STARTED_INTERVIEW));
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

        assertThat(seedChangeSet()).isEqualTo(SEED + " MARK_RAN");
        assertThat(marks()).isZero();
    }

    @Test
    void rollsBackTheMarksOfTheTwoInterviewsOnly() throws Exception {
        update();
        assertThat(marks()).isEqualTo(7);

        // With the changesets after it, such as 019
        run(new CommandScope(RollbackCountCommandStep.COMMAND_NAME)
                .addArgumentValue(RollbackCountCommandStep.COUNT_ARG, fromTheSeed()));

        assertThat(seedChangeSet()).isNull();
        assertThat(marks()).isZero();
        assertThat(jdbcTemplate.queryForObject("select count(*) from evaluation", Integer.class)).isEqualTo(3);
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

    /** How many changesets are applied from the seed on, the seed included: 0 when it is not applied. */
    private int fromTheSeed() {
        return jdbcTemplate.queryForObject("""
                select count(*) from databasechangelog
                where orderexecuted >= (select orderexecuted from databasechangelog where id = ?)
                """, Integer.class, SEED);
    }

    /** How the seed changeset was applied, or null when it is not. */
    private String seedChangeSet() {
        return jdbcTemplate.query("select id || ' ' || exectype from databasechangelog where id = ?",
                rs -> rs.next() ? rs.getString(1) : null, SEED);
    }

    private int marks() {
        return jdbcTemplate.queryForObject("select count(*) from evaluation_question", Integer.class);
    }

    private String evaluations() {
        return jdbcTemplate.queryForObject(
                "select string_agg(id || ':' || version || ':' || updated_at, ',' order by id) from evaluation",
                String.class);
    }
}
