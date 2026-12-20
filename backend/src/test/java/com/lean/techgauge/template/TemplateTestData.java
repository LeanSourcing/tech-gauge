package com.lean.techgauge.template;

import org.springframework.jdbc.core.JdbcTemplate;

/** Creates rows of other modules directly, because their repositories are not visible to this module. */
final class TemplateTestData {

    private final JdbcTemplate jdbcTemplate;

    TemplateTestData(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    Long seniorityLevel(String code) {
        return jdbcTemplate.queryForObject("""
                insert into seniority_level (code, name, display_order, active, version, created_at, updated_at)
                values (?, ?, 1, true, 0, now(), now())
                returning id
                """, Long.class, code, code.charAt(0) + code.substring(1).toLowerCase());
    }

    Long competency(String name, boolean active) {
        return jdbcTemplate.queryForObject("""
                insert into competency (name, category, evaluation_criteria, active, version, created_at, updated_at)
                values (?, 'BACKEND', 'Criteria', ?, 0, now(), now())
                returning id
                """, Long.class, name, active);
    }

    /** A role with a default duration of 90 minutes. */
    Long role(String name, Long seniorityLevel, boolean active) {
        return jdbcTemplate.queryForObject("""
                insert into engineering_role
                    (name, seniority_level_id, default_duration_minutes, active, version, created_at, updated_at)
                values (?, ?, 90, ?, 0, now(), now())
                returning id
                """, Long.class, name, seniorityLevel, active);
    }

    void roleCompetency(Long role, Long competency, int weight, boolean mandatory, Integer minimumScore, int order) {
        jdbcTemplate.update("""
                insert into engineering_role_competency
                    (engineering_role_id, competency_id, weight, mandatory, minimum_score, display_order)
                values (?, ?, ?, ?, ?, ?)
                """, role, competency, weight, mandatory, minimumScore, order);
    }

    /** A question with one version (number 1), which is its current version. */
    Long question(String title, Long competency, String status) {
        Long id = jdbcTemplate.queryForObject("""
                insert into question (title, competency_id, question_type, difficulty, estimated_duration_minutes,
                    status, current_version_number, version, created_at, updated_at)
                values (?, ?, 'THEORETICAL', 'ADVANCED', 15, ?, 1, 0, now(), now())
                returning id
                """, Long.class, title, competency, status);
        insertVersion(id, 1);
        return id;
    }

    /** Adds the next version to a question and makes it current; returns the new version's ID. */
    Long newVersion(Long question) {
        int number = jdbcTemplate.queryForObject(
                "update question set current_version_number = current_version_number + 1, version = version + 1 "
                        + "where id = ? returning current_version_number", Integer.class, question);
        return insertVersion(question, number);
    }

    Long versionId(Long question, int number) {
        return jdbcTemplate.queryForObject(
                "select id from question_version where question_id = ? and version_number = ?",
                Long.class, question, number);
    }

    void setQuestionStatus(Long question, String status) {
        jdbcTemplate.update("update question set status = ? where id = ?", status, question);
    }

    void moveQuestion(Long question, Long competency) {
        jdbcTemplate.update("update question set competency_id = ? where id = ?", competency, question);
    }

    void deactivateRole(Long role) {
        jdbcTemplate.update("update engineering_role set active = false where id = ?", role);
    }

    void deactivateCompetency(Long competency) {
        jdbcTemplate.update("update competency set active = false where id = ?", competency);
    }

    void deleteAll() {
        jdbcTemplate.update("delete from interview_template_question");
        jdbcTemplate.update("delete from interview_template_competency");
        jdbcTemplate.update("delete from interview_template");
        jdbcTemplate.update("delete from question_version");
        jdbcTemplate.update("delete from question");
        jdbcTemplate.update("delete from engineering_role_competency");
        jdbcTemplate.update("delete from engineering_role");
        jdbcTemplate.update("delete from competency");
        jdbcTemplate.update("delete from seniority_level");
    }

    private Long insertVersion(Long question, int number) {
        return jdbcTemplate.queryForObject("""
                insert into question_version (question_id, version_number, question_text, expected_answer,
                    rubric_score_1, rubric_score_2, rubric_score_3, rubric_score_4, rubric_score_5, created_at)
                values (?, ?, 'Text', 'Answer', 'One', 'Two', 'Three', 'Four', 'Five', now())
                returning id
                """, Long.class, question, number);
    }
}
