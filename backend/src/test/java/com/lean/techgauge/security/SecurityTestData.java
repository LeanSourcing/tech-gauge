package com.lean.techgauge.security;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Creates users directly, because the user module's repository is not visible here. */
final class SecurityTestData {

    static final String PASSWORD = "correct horse battery";

    private final JdbcTemplate jdbcTemplate;
    private final String passwordHash;

    SecurityTestData(JdbcTemplate jdbcTemplate, PasswordEncoder passwordEncoder) {
        this.jdbcTemplate = jdbcTemplate;
        this.passwordHash = passwordEncoder.encode(PASSWORD);
    }

    /** An active user whose password is {@link #PASSWORD}. */
    Long user(String email, String... roles) {
        return user(email, true, false, roles);
    }

    Long user(String email, boolean active, boolean mustChangePassword, String... roles) {
        Long id = jdbcTemplate.queryForObject("""
                insert into app_user (email, first_name, last_name, password_hash, must_change_password,
                    password_changed_at, tokens_valid_from, failed_login_attempts, active, version, created_at,
                    updated_at)
                values (?, 'Ada', 'Lovelace', ?, ?, now() - interval '1 day', now() - interval '1 day', 0, ?, 0,
                    now(), now())
                returning id
                """, Long.class, email, passwordHash, mustChangePassword, active);
        for (String role : roles) {
            jdbcTemplate.update("insert into app_user_role (user_id, role) values (?, ?)", id, role);
        }
        return id;
    }

    void deleteAll() {
        jdbcTemplate.update("delete from audit_log");
        jdbcTemplate.update("delete from refresh_token");
        jdbcTemplate.update("delete from app_user_role");
        jdbcTemplate.update("delete from app_user");
    }
}
