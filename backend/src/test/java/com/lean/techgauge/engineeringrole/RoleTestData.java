package com.lean.techgauge.engineeringrole;

import org.springframework.jdbc.core.JdbcTemplate;

/** Creates rows of other modules directly, because their repositories are not visible to this module. */
final class RoleTestData {

    private final JdbcTemplate jdbcTemplate;

    RoleTestData(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    Long seniorityLevel(String code, boolean active) {
        Long id = jdbcTemplate.queryForObject("""
                insert into seniority_level (code, name, display_order, active, version, created_at, updated_at)
                values (?, ?, 1, ?, 0, now(), now())
                returning id
                """, Long.class, code, code.charAt(0) + code.substring(1).toLowerCase(), active);
        return id;
    }

    Long competency(String name, boolean active) {
        Long id = jdbcTemplate.queryForObject("""
                insert into competency (name, category, evaluation_criteria, active, version, created_at, updated_at)
                values (?, 'BACKEND', 'Criteria', ?, 0, now(), now())
                returning id
                """, Long.class, name, active);
        return id;
    }

    void deactivateSeniorityLevel(Long id) {
        jdbcTemplate.update("update seniority_level set active = false where id = ?", id);
    }

    void deactivateCompetency(Long id) {
        jdbcTemplate.update("update competency set active = false where id = ?", id);
    }

    void deleteAll() {
        jdbcTemplate.update("delete from engineering_role_competency");
        jdbcTemplate.update("delete from engineering_role");
        jdbcTemplate.update("delete from competency");
        jdbcTemplate.update("delete from seniority_level");
    }
}
