package com.lean.techgauge.questionbank;

import org.springframework.jdbc.core.JdbcTemplate;

/** Creates rows of other modules directly, because their repositories are not visible to this module. */
final class QuestionTestData {

    private final JdbcTemplate jdbcTemplate;

    QuestionTestData(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    Long seniorityLevel(String code, int displayOrder, boolean active) {
        Long id = jdbcTemplate.queryForObject("""
                insert into seniority_level (code, name, display_order, active, version, created_at, updated_at)
                values (?, ?, ?, ?, 0, now(), now())
                returning id
                """, Long.class, code, code.charAt(0) + code.substring(1).toLowerCase(), displayOrder, active);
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
        jdbcTemplate.update("delete from question_version_follow_up");
        jdbcTemplate.update("delete from question_version");
        jdbcTemplate.update("delete from question_tag");
        jdbcTemplate.update("delete from question_seniority_level");
        jdbcTemplate.update("delete from question");
        jdbcTemplate.update("delete from competency");
        jdbcTemplate.update("delete from seniority_level");
    }
}
