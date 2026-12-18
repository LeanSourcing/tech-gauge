package com.lean.techgauge.engineeringrole;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/** Creates rows of other modules directly, because their repositories are not visible to this module. */
final class RoleTestData {

    private final JdbcTemplate jdbcTemplate;

    RoleTestData(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    UUID seniorityLevel(String code, boolean active) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                insert into seniority_level (id, code, name, display_order, active, version, created_at, updated_at)
                values (?, ?, ?, 1, ?, 0, now(), now())
                """, id, code, code.charAt(0) + code.substring(1).toLowerCase(), active);
        return id;
    }

    UUID competency(String name, boolean active) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                insert into competency (id, name, category, evaluation_criteria, active, version, created_at, updated_at)
                values (?, ?, 'BACKEND', 'Criteria', ?, 0, now(), now())
                """, id, name, active);
        return id;
    }

    void deactivateSeniorityLevel(UUID id) {
        jdbcTemplate.update("update seniority_level set active = false where id = ?", id);
    }

    void deactivateCompetency(UUID id) {
        jdbcTemplate.update("update competency set active = false where id = ?", id);
    }

    void deleteAll() {
        jdbcTemplate.update("delete from engineering_role_competency");
        jdbcTemplate.update("delete from engineering_role");
        jdbcTemplate.update("delete from competency");
        jdbcTemplate.update("delete from seniority_level");
    }
}
