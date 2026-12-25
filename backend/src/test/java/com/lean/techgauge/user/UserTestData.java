package com.lean.techgauge.user;

import org.springframework.jdbc.core.JdbcTemplate;

/** Creates users directly, so that tests control every column. */
final class UserTestData {

    /** Not a valid hash; such users can be managed but would never log in. */
    static final String UNUSABLE_HASH = "{noop}unusable";

    private final JdbcTemplate jdbcTemplate;

    UserTestData(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    Long user(String email, String firstName, String lastName, boolean active, ApplicationRole... roles) {
        Long id = jdbcTemplate.queryForObject("""
                insert into app_user (email, first_name, last_name, password_hash, must_change_password,
                    password_changed_at, failed_login_attempts, active, version, created_at, updated_at)
                values (?, ?, ?, ?, false, now(), 0, ?, 0, now(), now())
                returning id
                """, Long.class, email, firstName, lastName, UNUSABLE_HASH, active);
        for (ApplicationRole role : roles) {
            jdbcTemplate.update("insert into app_user_role (user_id, role) values (?, ?)", id, role.name());
        }
        return id;
    }

    Long administrator(String email) {
        return user(email, "Admin", email.substring(0, email.indexOf('@')), true, ApplicationRole.TECHNICAL_ADMIN);
    }

    /**
     * The administrator who acts in the requests, at a fixed ID: the audit log refers to them (AUD A1). Inactive and
     * without roles, so that the rules about the last active administrator do not count them.
     */
    void actor(Long id) {
        jdbcTemplate.update("""
                insert into app_user (id, email, first_name, last_name, password_hash, must_change_password,
                    password_changed_at, failed_login_attempts, active, version, created_at, updated_at)
                overriding system value
                values (?, 'acting-admin@example.com', 'Acting', 'Admin', ?, false, now(), 0, false, 0, now(), now())
                """, id, UNUSABLE_HASH);
    }

    void deleteAll() {
        jdbcTemplate.update("delete from audit_log");
        jdbcTemplate.update("delete from refresh_token");
        jdbcTemplate.update("delete from app_user_role");
        jdbcTemplate.update("delete from app_user");
    }
}
