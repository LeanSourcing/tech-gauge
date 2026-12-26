package com.lean.techgauge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import liquibase.Contexts;
import liquibase.Liquibase;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Without the application's database role the migration halts with a message that names it (AUD-09), instead of
 * skipping the grants. A database of its own, so that no other test is affected.
 */
class ApplicationRoleMissingTests {

    private static final String CHANGELOG = "db/changelog/db.changelog-master.yaml";

    @Test
    void haltsAtTheGrantsWhenTheRoleDoesNotExist() throws Exception {
        try (PostgreSQLContainer database = TestcontainersConfiguration.newDatabase(false)) {
            database.start();
            try (Connection connection = DriverManager.getConnection(database.getJdbcUrl(),
                    database.getUsername(), database.getPassword())) {
                Database liquibaseDatabase = DatabaseFactory.getInstance()
                        .findCorrectDatabaseImplementation(new JdbcConnection(connection));
                Liquibase liquibase = new Liquibase(CHANGELOG, new ClassLoaderResourceAccessor(), liquibaseDatabase);
                liquibase.setChangeLogParameter("appRole", "techgauge_missing_role");

                assertThatThrownBy(() -> liquibase.update(new Contexts("main")))
                        .hasStackTraceContaining("techgauge_missing_role")
                        .hasStackTraceContaining("does not exist");
            }
            try (Connection connection = DriverManager.getConnection(database.getJdbcUrl(),
                    database.getUsername(), database.getPassword());
                    var statement = connection.createStatement();
                    var rows = statement.executeQuery("select count(*) from databasechangelog "
                            + "where id = '023-grant-application-role-privileges'")) {
                rows.next();
                assertThat(rows.getLong(1)).as("the grants changeset is not recorded as run").isZero();
            }
        }
    }
}
