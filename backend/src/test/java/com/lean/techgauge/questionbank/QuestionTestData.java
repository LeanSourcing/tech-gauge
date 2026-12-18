package com.lean.techgauge.questionbank;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/** Creates rows of other modules directly, because their repositories are not visible to this module. */
final class QuestionTestData {

    private final JdbcTemplate jdbcTemplate;

    QuestionTestData(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    UUID seniorityLevel(String code, int displayOrder, boolean active) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                insert into seniority_level (id, code, name, display_order, active, version, created_at, updated_at)
                values (?, ?, ?, ?, ?, 0, now(), now())
                """, id, code, code.charAt(0) + code.substring(1).toLowerCase(), displayOrder, active);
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
        jdbcTemplate.update("delete from question_version_follow_up");
        jdbcTemplate.update("delete from question_version");
        jdbcTemplate.update("delete from question_tag");
        jdbcTemplate.update("delete from question_seniority_level");
        jdbcTemplate.update("delete from question");
        jdbcTemplate.update("delete from competency");
        jdbcTemplate.update("delete from seniority_level");
    }
}
