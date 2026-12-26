package com.lean.techgauge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * The application's restricted database role (AUD-09): it reads and adds to the audit log but cannot change, delete
 * or truncate it, and it works on every other table, including tables created later. The tests connect to the
 * database as the role itself; the application context supplies the migrated database (as the owner).
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AuditLogPrivilegeTests {

    private static final String INSERT = "insert into audit_log (occurred_at, action, entity_type, entity_id) "
            + "values (now(), 'PRIVILEGE_TEST', 'TEST', 1)";
    private static final String INSUFFICIENT_PRIVILEGE = "42501";

    @Autowired
    private JdbcTemplate owner;

    @Autowired
    private PostgreSQLContainer database;

    @AfterEach
    void cleanUp() {
        owner.update("delete from audit_log where action = 'PRIVILEGE_TEST'");
        owner.execute("drop table if exists privilege_probe");
    }

    private Connection appConnection() throws SQLException {
        return DriverManager.getConnection(database.getJdbcUrl(), TestcontainersConfiguration.APP_ROLE,
                TestcontainersConfiguration.APP_PASSWORD);
    }

    @Test
    void addsToAndReadsTheAuditLog() throws SQLException {
        try (Connection connection = appConnection(); Statement statement = connection.createStatement()) {
            assertThat(statement.executeUpdate(INSERT)).isEqualTo(1);
            try (ResultSet rows = statement.executeQuery(
                    "select count(*) from audit_log where action = 'PRIVILEGE_TEST'")) {
                rows.next();
                assertThat(rows.getLong(1)).isEqualTo(1);
            }
        }
    }

    @Test
    void cannotUpdateDeleteOrTruncateTheAuditLog() throws SQLException {
        try (Connection connection = appConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate(INSERT);
            for (String refused : new String[] {"update audit_log set action = 'CHANGED'", "delete from audit_log",
                    "truncate table audit_log"}) {
                assertThatThrownBy(() -> statement.execute(refused)).as(refused)
                        .isInstanceOfSatisfying(SQLException.class,
                                e -> assertThat(e.getSQLState()).isEqualTo(INSUFFICIENT_PRIVILEGE));
            }
        }
        assertThat(owner.queryForObject("select count(*) from audit_log where action = 'PRIVILEGE_TEST'", Long.class))
                .isEqualTo(1);
    }

    @Test
    void hasNoPrivilegesBeyondTheLogin() {
        assertThat(owner.queryForMap("""
                select rolsuper, rolcreatedb, rolcreaterole, rolcanlogin, rolinherit, rolreplication, rolbypassrls
                from pg_roles where rolname = ?
                """, TestcontainersConfiguration.APP_ROLE))
                .containsEntry("rolsuper", false)
                .containsEntry("rolcreatedb", false)
                .containsEntry("rolcreaterole", false)
                .containsEntry("rolcanlogin", true)
                .containsEntry("rolinherit", false)
                .containsEntry("rolreplication", false)
                .containsEntry("rolbypassrls", false);
        assertThat(owner.queryForObject("""
                select count(*) from pg_auth_members where member = (select oid from pg_roles where rolname = ?)
                """, Long.class, TestcontainersConfiguration.APP_ROLE)).isZero();
        assertThat(owner.queryForObject("select count(*) from pg_class where relowner = "
                + "(select oid from pg_roles where rolname = ?)", Long.class, TestcontainersConfiguration.APP_ROLE))
                .as("objects owned by the role").isZero();
        assertThat(owner.queryForObject("select has_schema_privilege(?, 'public', 'USAGE')", Boolean.class,
                TestcontainersConfiguration.APP_ROLE)).isTrue();
        assertThat(owner.queryForObject("select has_schema_privilege(?, 'public', 'CREATE')", Boolean.class,
                TestcontainersConfiguration.APP_ROLE)).isFalse();
    }

    @Test
    void cannotReadLiquibasesTables() throws SQLException {
        try (Connection connection = appConnection(); Statement statement = connection.createStatement()) {
            for (String table : new String[] {"databasechangelog", "databasechangeloglock"}) {
                assertThatThrownBy(() -> statement.execute("select * from " + table)).as(table)
                        .isInstanceOfSatisfying(SQLException.class,
                                e -> assertThat(e.getSQLState()).isEqualTo(INSUFFICIENT_PRIVILEGE));
            }
        }
    }

    @Test
    void worksOnOtherTablesAndOnTablesTheOwnerCreatesLater() throws SQLException {
        owner.execute("create table privilege_probe (id bigint generated always as identity primary key, v text)");
        try (Connection connection = appConnection(); Statement statement = connection.createStatement()) {
            assertThat(statement.executeUpdate("insert into privilege_probe (v) values ('a')")).isEqualTo(1);
            assertThat(statement.executeUpdate("update privilege_probe set v = 'b'")).isEqualTo(1);
            try (ResultSet rows = statement.executeQuery("select v from privilege_probe")) {
                rows.next();
                assertThat(rows.getString(1)).isEqualTo("b");
            }
            assertThat(statement.executeUpdate("delete from privilege_probe")).isEqualTo(1);
            assertThatThrownBy(() -> statement.execute("drop table privilege_probe")).isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.execute("create table privilege_other (id bigint)"))
                    .isInstanceOfSatisfying(SQLException.class,
                            e -> assertThat(e.getSQLState()).isEqualTo(INSUFFICIENT_PRIVILEGE));
        }
    }

    @Test
    void worksOnAnExistingTableWithItsIdentitySequence() throws SQLException {
        try (Connection connection = appConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("insert into seniority_level (code, name, display_order, active, version, created_at, "
                    + "updated_at) values ('PRIV', 'Privilege', 99, true, 0, now(), now())");
            assertThat(statement.executeUpdate("delete from seniority_level where code = 'PRIV'")).isEqualTo(1);
        }
    }
}
