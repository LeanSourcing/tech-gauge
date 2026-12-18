package com.lean.techgauge.user;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/** Creates users directly, so that tests control every column. */
final class UserTestData {

    /** Not a valid hash; such users can be managed but would never log in. */
    static final String UNUSABLE_HASH = "{noop}unusable";

    private final JdbcTemplate jdbcTemplate;

    UserTestData(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    UUID user(String email, String firstName, String lastName, boolean active, ApplicationRole... roles) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                insert into app_user (id, email, first_name, last_name, password_hash, must_change_password,
                    password_changed_at, failed_login_attempts, active, version, created_at, updated_at)
                values (?, ?, ?, ?, ?, false, now(), 0, ?, 0, now(), now())
                """, id, email, firstName, lastName, UNUSABLE_HASH, active);
        for (ApplicationRole role : roles) {
            jdbcTemplate.update("insert into app_user_role (user_id, role) values (?, ?)", id, role.name());
        }
        return id;
    }

    UUID administrator(String email) {
        return user(email, "Admin", email.substring(0, email.indexOf('@')), true, ApplicationRole.TECHNICAL_ADMIN);
    }

    void deleteAll() {
        jdbcTemplate.update("delete from refresh_token");
        jdbcTemplate.update("delete from app_user_role");
        jdbcTemplate.update("delete from app_user");
    }
}
