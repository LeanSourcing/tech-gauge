package com.lean.techgauge.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lean.techgauge.TestcontainersConfiguration;
import com.lean.techgauge.common.PageQuery;
import jakarta.persistence.EntityManagerFactory;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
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

@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@Import(TestcontainersConfiguration.class)
class UserPersistenceTests {

    @Autowired
    private UserService service;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private UserTestData data;

    @BeforeEach
    void setUp() {
        data = new UserTestData(jdbcTemplate);
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    @ParameterizedTest
    @CsvSource({
            "Ada@example.com, Ada, Lovelace, hash, 0,  ck_app_user_email",
            "ada.example.com, Ada, Lovelace, hash, 0,  ck_app_user_email",
            "ada@example.com, ' ', Lovelace, hash, 0,  ck_app_user_first_name",
            "ada@example.com, Ada, '  ',     hash, 0,  ck_app_user_last_name",
            "ada@example.com, Ada, Lovelace, ' ',  0,  ck_app_user_password_hash",
            "ada@example.com, Ada, Lovelace, hash, -1, ck_app_user_failed_login_attempts"
    })
    void databaseRejectsInvalidUsers(String email, String firstName, String lastName, String hash, int attempts,
            String expectedError) {
        assertThatThrownBy(() -> insertUser(email, firstName, lastName, hash, attempts))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(expectedError);
    }

    @Test
    void databaseRequiresUniqueEmails() {
        insertUser("ada@example.com", "Ada", "Lovelace", "hash", 0);

        assertThatThrownBy(() -> insertUser("ada@example.com", "Other", "User", "hash", 0))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_app_user_email");
    }

    @Test
    void databaseRejectsInvalidRoles() {
        UUID id = insertUser("ada@example.com", "Ada", "Lovelace", "hash", 0);
        jdbcTemplate.update("insert into app_user_role (user_id, role) values (?, 'HR')", id);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "insert into app_user_role (user_id, role) values (?, 'ADMIN')", id))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_app_user_role_role");
        assertThatThrownBy(() -> jdbcTemplate.update(
                "insert into app_user_role (user_id, role) values (?, 'HR')", id))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("pk_app_user_role");
        assertThatThrownBy(() -> jdbcTemplate.update(
                "insert into app_user_role (user_id, role) values (?, 'HR')", UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_app_user_role_user");
    }

    @Test
    void fillsTheAssignmentTime() {
        UUID id = insertUser("ada@example.com", "Ada", "Lovelace", "hash", 0);
        jdbcTemplate.update("insert into app_user_role (user_id, role) values (?, 'HR')", id);

        assertThat(jdbcTemplate.queryForObject(
                "select assigned_at > now() - interval '1 minute' from app_user_role", Boolean.class)).isTrue();
    }

    @Test
    void listsAPageWithABoundedNumberOfQueries() {
        for (int index = 0; index < 12; index++) {
            data.user("user%02d@example.com".formatted(index), "User", "Number %02d".formatted(index), true,
                    ApplicationRole.HR, ApplicationRole.INTERVIEWER);
        }
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        assertThat(service.list(new UserFilter(null, null, null), new PageQuery(0, 20, null, null)).content())
                .hasSize(12)
                .allSatisfy(user -> assertThat(user.roles()).hasSize(2));
        // The page, the count and one batch of roles
        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(3);
    }

    private UUID insertUser(String email, String firstName, String lastName, String hash, int attempts) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                insert into app_user (id, email, first_name, last_name, password_hash, must_change_password,
                    password_changed_at, failed_login_attempts, active, version, created_at, updated_at)
                values (?, ?, ?, ?, ?, true, now(), ?, true, 0, now(), now())
                """, id, email, firstName, lastName, hash, attempts);
        return id;
    }
}
