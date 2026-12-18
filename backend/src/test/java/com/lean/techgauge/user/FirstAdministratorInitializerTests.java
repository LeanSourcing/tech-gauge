package com.lean.techgauge.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lean.techgauge.TestcontainersConfiguration;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class FirstAdministratorInitializerTests {

    private static final String PASSWORD = "first admin password";

    @Autowired
    private UserService service;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private UserTestData data;

    @BeforeEach
    void setUp() {
        data = new UserTestData(jdbcTemplate);
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    @Test
    void createsTheFirstAdministratorWithATemporaryPassword() {
        run(" Admin@Example.com ", PASSWORD);

        Map<String, Object> user = jdbcTemplate.queryForMap(
                "select email, password_hash, must_change_password, active from app_user");
        assertThat(user.get("email")).isEqualTo("admin@example.com");
        assertThat(passwordEncoder.matches(PASSWORD, (String) user.get("password_hash"))).isTrue();
        assertThat(user.get("must_change_password")).isEqualTo(true);
        assertThat(user.get("active")).isEqualTo(true);
        assertThat(jdbcTemplate.queryForList("select role from app_user_role", String.class))
                .containsExactly("TECHNICAL_ADMIN");
    }

    @Test
    void doesNothingWhenAnActiveAdministratorExists() {
        data.administrator("ada@example.com");

        run("admin@example.com", PASSWORD);

        assertThat(jdbcTemplate.queryForList("select email from app_user", String.class))
                .containsExactly("ada@example.com");
    }

    @Test
    void doesNothingWithoutConfiguration() {
        run("", "");
        run("admin@example.com", "");

        assertThat(jdbcTemplate.queryForObject("select count(*) from app_user", Integer.class)).isZero();
    }

    @Test
    void createsAnAdministratorWhenTheOnlyAdministratorIsInactive() {
        data.user("old@example.com", "Old", "Admin", false, ApplicationRole.TECHNICAL_ADMIN);

        run("admin@example.com", PASSWORD);

        assertThat(jdbcTemplate.queryForObject("select count(*) from app_user where active", Integer.class)).isOne();
    }

    @ParameterizedTest
    @CsvSource({
            "not-an-email,      first admin password, TECHGAUGE_ADMIN_EMAIL is not a valid email address.",
            "admin@example.com, short,                TECHGAUGE_ADMIN_PASSWORD must have 12 to 64 characters.",
            "admin@example.com, admin@example.com,    TECHGAUGE_ADMIN_PASSWORD must not be the email address."
    })
    void stopsTheStartupWhenTheConfigurationIsInvalid(String email, String password, String message) {
        assertThatThrownBy(() -> run(email, password))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(message)
                .message().doesNotContain(PASSWORD);
        assertThat(jdbcTemplate.queryForObject("select count(*) from app_user", Integer.class)).isZero();
    }

    @Test
    void doesNotTakeOverAnExistingAccount() {
        data.user("admin@example.com", "Ada", "Lovelace", true, ApplicationRole.HR);

        assertThatThrownBy(() -> run("admin@example.com", PASSWORD)).isInstanceOf(IllegalStateException.class);
        assertThat(jdbcTemplate.queryForList("select role from app_user_role", String.class)).containsExactly("HR");
    }

    private void run(String email, String password) {
        new FirstAdministratorInitializer(service, email, password).run(null);
    }
}
