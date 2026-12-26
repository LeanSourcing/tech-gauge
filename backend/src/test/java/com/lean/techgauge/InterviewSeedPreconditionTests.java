package com.lean.techgauge;

import static org.assertj.core.api.Assertions.assertThat;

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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * When the interview seed (changeset 014) is skipped. Each test rolls the changeset back, changes the seeded data and
 * applies it again; the data is restored afterwards. This class has its own database container.
 */
@SpringBootTest(properties = {"spring.liquibase.contexts=main,seed", "techgauge.test.context=interview-seed"})
@Import(TestcontainersConfiguration.class)
class InterviewSeedPreconditionTests {

    private static final String CHANGELOG = "db/changelog/db.changelog-master.yaml";
    private static final String CONTEXTS = "main,seed";

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void rollBackTheInterviewSeed() throws Exception {
        // Rolls back changeset 014, run or skipped, with the changesets applied after it
        int fromTheSeed = jdbcTemplate.queryForObject("""
                select count(*) from databasechangelog
                where orderexecuted >= (select orderexecuted from databasechangelog where id = '014-seed-interviews')
                """, Integer.class);
        if (fromTheSeed > 0) {
            run(new CommandScope(RollbackCountCommandStep.COMMAND_NAME)
                    .addArgumentValue(RollbackCountCommandStep.COUNT_ARG, fromTheSeed));
        }
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from databasechangelog where id = '014-seed-interviews'", Integer.class)).isZero();
        assertThat(seededRows()).isEqualTo("0 0");
    }

    @Test
    void appliesTheSeedWhenNothingChanged() throws Exception {
        update();

        assertThat(seedChangeSet()).isEqualTo("014-seed-interviews EXECUTED");
        assertThat(seededRows()).isEqualTo("5 3");
    }

    @Test
    void skipsTheSeedWhenATemplateChangedRecently() throws Exception {
        jdbcTemplate.update("update interview_template set updated_at = now() - interval '2 days' "
                + "where name = 'Technical Screening'");
        try {
            update();
        } finally {
            jdbcTemplate.update("update interview_template set updated_at = created_at "
                    + "where name = 'Technical Screening'");
        }

        assertThat(seedChangeSet()).isEqualTo("014-seed-interviews MARK_RAN");
        assertThat(seededRows()).isEqualTo("0 0");
    }

    @Test
    void skipsTheSeedWhenATemplateHasAQuestionOutsideItsCompetencies() throws Exception {
        Long question = jdbcTemplate.queryForObject("""
                select q.id from question q
                join interview_template_question tq on tq.question_id = q.id
                join interview_template t on t.id = tq.interview_template_id
                where t.name = 'Technical Screening' order by tq.display_order limit 1
                """, Long.class);
        Long competency = jdbcTemplate.queryForObject("select competency_id from question where id = ?", Long.class,
                question);
        jdbcTemplate.update("update question set competency_id = (select id from competency where name = 'Leadership') "
                + "where id = ?", question);
        try {
            update();
        } finally {
            jdbcTemplate.update("update question set competency_id = ? where id = ?", competency, question);
        }

        assertThat(seedChangeSet()).isEqualTo("014-seed-interviews MARK_RAN");
        assertThat(seededRows()).isEqualTo("0 0");
    }

    @Test
    void skipsTheSeedWhenAnApplicationIsNoLongerOpen() throws Exception {
        String application = """
                candidate_id = (select id from candidate where email = 'emma.clarke@example.com') and status = ?
                """;
        jdbcTemplate.update("update candidate_application set status = 'WITHDRAWN' where " + application
                + " and recruitment_reference is not null", "NEW");
        try {
            update();
        } finally {
            jdbcTemplate.update("update candidate_application set status = 'NEW' where " + application
                    + " and recruitment_reference is not null", "WITHDRAWN");
        }

        assertThat(seedChangeSet()).isEqualTo("014-seed-interviews MARK_RAN");
        assertThat(seededRows()).isEqualTo("0 0");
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

    /** How the seed changeset was applied; the changesets after it do not matter here. */
    private String seedChangeSet() {
        return jdbcTemplate.queryForObject(
                "select id || ' ' || exectype from databasechangelog where id = '014-seed-interviews'",
                String.class);
    }

    /** The interviews of the two seeded candidates and the seeded interviewers. */
    private String seededRows() {
        return jdbcTemplate.queryForObject("""
                select (select count(*) from interview i join candidate c on c.id = i.candidate_id
                        where c.email in ('maria.jensen@example.com', 'emma.clarke@example.com')) || ' '
                    || (select count(*) from app_user where email like '%@example.com')
                """, String.class);
    }
}
