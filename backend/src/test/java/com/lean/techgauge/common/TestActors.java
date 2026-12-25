package com.lean.techgauge.common;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * The acting user of tests that change the technical administrator's catalogue. Audit entries refer to their actor
 * (AUD A1), so the tests act as a stored user instead of a made-up name.
 */
public final class TestActors {

    private static final String EMAIL = "catalogue-admin@example.com";

    private final JdbcTemplate jdbcTemplate;

    public TestActors(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** The ID, as the principal's name, of an active technical administrator, stored on first use. */
    public String technicalAdministrator() {
        Long id = jdbcTemplate.query("select id from app_user where email = ?",
                rows -> rows.next() ? rows.getLong(1) : null, EMAIL);
        if (id == null) {
            id = jdbcTemplate.queryForObject("""
                    insert into app_user (email, first_name, last_name, password_hash, must_change_password,
                        password_changed_at, failed_login_attempts, active, version, created_at, updated_at)
                    values (?, 'Catalogue', 'Admin', '{noop}unused', false, now(), 0, true, 0, now(), now())
                    returning id
                    """, Long.class, EMAIL);
            jdbcTemplate.update("insert into app_user_role (user_id, role) values (?, 'TECHNICAL_ADMIN')", id);
        }
        return String.valueOf(id);
    }

    /** Removes the audit entries and the administrator, so that other tests count only their own users. */
    public void deleteAll() {
        jdbcTemplate.update("delete from audit_log");
        jdbcTemplate.update("delete from app_user_role where user_id in (select id from app_user where email = ?)",
                EMAIL);
        jdbcTemplate.update("delete from app_user where email = ?", EMAIL);
    }
}
