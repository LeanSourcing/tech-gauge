package com.lean.techgauge.candidate;

import org.springframework.jdbc.core.JdbcTemplate;

/** Creates rows of other modules directly, because their repositories are not visible to this module. */
final class CandidateTestData {

    private final JdbcTemplate jdbcTemplate;

    CandidateTestData(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    Long seniorityLevel(String code) {
        return jdbcTemplate.queryForObject("""
                insert into seniority_level (code, name, display_order, active, version, created_at, updated_at)
                values (?, ?, 1, true, 0, now(), now())
                returning id
                """, Long.class, code, code.charAt(0) + code.substring(1).toLowerCase());
    }

    Long role(String name, Long seniorityLevel, boolean active) {
        return jdbcTemplate.queryForObject("""
                insert into engineering_role
                    (name, seniority_level_id, default_duration_minutes, active, version, created_at, updated_at)
                values (?, ?, 60, ?, 0, now(), now())
                returning id
                """, Long.class, name, seniorityLevel, active);
    }

    void setRoleActive(Long role, boolean active) {
        jdbcTemplate.update("update engineering_role set active = ? where id = ?", active, role);
    }

    Long candidate(String fullName, String email) {
        return jdbcTemplate.queryForObject("""
                insert into candidate (full_name, email, version, created_at, updated_at)
                values (?, ?, 0, now(), now())
                returning id
                """, Long.class, fullName, email);
    }

    Long application(Long candidate, Long role, String status) {
        return jdbcTemplate.queryForObject("""
                insert into candidate_application
                    (candidate_id, engineering_role_id, applied_on, status, created_at, updated_at)
                values (?, ?, current_date, ?, now(), now())
                returning id
                """, Long.class, candidate, role, status);
    }

    void deleteAll() {
        jdbcTemplate.update("delete from candidate_application");
        jdbcTemplate.update("delete from candidate");
        jdbcTemplate.update("delete from engineering_role");
        jdbcTemplate.update("delete from seniority_level");
    }
}
