package com.lean.techgauge.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import com.lean.techgauge.TestcontainersConfiguration;
import com.lean.techgauge.audit.AuditActor;
import com.lean.techgauge.audit.AuditActors;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** The names of audit entries' actors (AUD N5), implemented by this module for the audit log. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class UserAuditActorsTests {

    @Autowired
    private AuditActors actors;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from app_user where email like 'actor-%@example.com'");
    }

    @Test
    void namesTheUsersThatExistDeactivatedOnesIncluded() {
        long ada = store("actor-ada@example.com", "Ada", "Lovelace", true);
        long grace = store("actor-grace@example.com", "Grace", "Hopper", false);

        assertThat(actors.findAll(List.of(ada, grace, 999_999L))).containsOnly(
                entry(ada, new AuditActor(ada, "Ada", "Lovelace")),
                entry(grace, new AuditActor(grace, "Grace", "Hopper")));
    }

    @Test
    void namesNobodyWithoutIds() {
        assertThat(actors.findAll(List.of())).isEmpty();
    }

    private long store(String email, String firstName, String lastName, boolean active) {
        return jdbcTemplate.queryForObject("""
                insert into app_user (email, first_name, last_name, password_hash, must_change_password,
                    password_changed_at, failed_login_attempts, active, version, created_at, updated_at)
                values (?, ?, ?, '{noop}unused', false, now(), 0, ?, 0, now(), now())
                returning id
                """, Long.class, email, firstName, lastName, active);
    }
}
