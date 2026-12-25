package com.lean.techgauge.interview;

import org.springframework.jdbc.core.JdbcTemplate;

/** Creates rows of other modules directly, because their repositories are not visible to this module. */
final class InterviewTestData {

    private final JdbcTemplate jdbcTemplate;

    InterviewTestData(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** The rows of a usable interview: an active template with two competencies and questions, an application. */
    record Setup(Long role, Long java, Long design, Long jvmQuestion, Long designQuestion, Long template,
            Long candidate, Long application, Long interviewer) {
    }

    Setup standard() {
        Long role = role("Senior Software Developer", seniorityLevel("SENIOR"));
        Long java = competency("Java and JVM", "BACKEND");
        Long design = competency("System Design", "ARCHITECTURE");
        Long jvmQuestion = question("JVM memory model", java, "Explain the JVM memory model.", "A follow-up");
        Long designQuestion = question("Design a rate limiter", design, "Design a distributed rate limiter.");
        Long template = template("Senior Developer", role, "ACTIVE");
        templateCompetency(template, java, 60, true, 3, 0);
        templateCompetency(template, design, 40, false, null, 1);
        templateQuestion(template, jvmQuestion, null, 0);
        templateQuestion(template, designQuestion, 25, 1);
        Long candidate = candidate("Ada Lovelace", "ada@example.com");
        Long application = application(candidate, role, "NEW");
        Long interviewer = user("Grace", "Hopper", true, "INTERVIEWER");
        return new Setup(role, java, design, jvmQuestion, designQuestion, template, candidate, application,
                interviewer);
    }

    Long seniorityLevel(String code) {
        return jdbcTemplate.queryForObject("""
                insert into seniority_level (code, name, display_order, active, version, created_at, updated_at)
                values (?, ?, 1, true, 0, now(), now())
                returning id
                """, Long.class, code, code.charAt(0) + code.substring(1).toLowerCase());
    }

    Long role(String name, Long seniorityLevel) {
        return jdbcTemplate.queryForObject("""
                insert into engineering_role
                    (name, seniority_level_id, default_duration_minutes, active, version, created_at, updated_at)
                values (?, ?, 60, true, 0, now(), now())
                returning id
                """, Long.class, name, seniorityLevel);
    }

    Long competency(String name, String category) {
        return jdbcTemplate.queryForObject("""
                insert into competency (name, category, evaluation_criteria, active, version, created_at, updated_at)
                values (?, ?, 'Criteria', true, 0, now(), now())
                returning id
                """, Long.class, name, category);
    }

    void renameCompetency(Long competency, String name) {
        jdbcTemplate.update("update competency set name = ?, version = version + 1 where id = ?", name, competency);
    }

    /** An active question with version 1, which has the given text and follow-up questions. */
    Long question(String title, Long competency, String text, String... followUps) {
        Long id = jdbcTemplate.queryForObject("""
                insert into question (title, competency_id, question_type, difficulty, estimated_duration_minutes,
                    status, current_version_number, version, created_at, updated_at)
                values (?, ?, 'SYSTEM_DESIGN', 'EXPERT', 20, 'ACTIVE', 1, 0, now(), now())
                returning id
                """, Long.class, title, competency);
        insertVersion(id, 1, text, followUps);
        return id;
    }

    /** Adds the next version with the given text and makes it current; returns the new version's ID. */
    Long newVersion(Long question, String text) {
        int number = jdbcTemplate.queryForObject(
                "update question set current_version_number = current_version_number + 1, version = version + 1 "
                        + "where id = ? returning current_version_number", Integer.class, question);
        return insertVersion(question, number, text);
    }

    Long versionId(Long question, int number) {
        return jdbcTemplate.queryForObject(
                "select id from question_version where question_id = ? and version_number = ?",
                Long.class, question, number);
    }

    void retitleQuestion(Long question, String title) {
        jdbcTemplate.update("update question set title = ?, version = version + 1 where id = ?", title, question);
    }

    void moveQuestion(Long question, Long competency) {
        jdbcTemplate.update("update question set competency_id = ? where id = ?", competency, question);
    }

    /** A template of 45 minutes with version 3, without competencies or questions. */
    Long template(String name, Long role, String status) {
        return jdbcTemplate.queryForObject("""
                insert into interview_template
                    (name, engineering_role_id, duration_minutes, status, version, created_at, updated_at)
                values (?, ?, 45, ?, 3, now(), now())
                returning id
                """, Long.class, name, role, status);
    }

    void templateCompetency(Long template, Long competency, int weight, boolean mandatory, Integer minimumScore,
            int order) {
        jdbcTemplate.update("""
                insert into interview_template_competency
                    (interview_template_id, competency_id, weight, mandatory, minimum_score, display_order)
                values (?, ?, ?, ?, ?, ?)
                """, template, competency, weight, mandatory, minimumScore, order);
    }

    /** Uses the question's version 1. */
    void templateQuestion(Long template, Long question, Integer allocatedMinutes, int order) {
        jdbcTemplate.update("""
                insert into interview_template_question
                    (interview_template_id, question_id, question_version_id, allocated_duration_minutes,
                    display_order)
                values (?, ?, ?, ?, ?)
                """, template, question, versionId(question, 1), allocatedMinutes, order);
    }

    void changeTemplate(Long template, String name, String status) {
        jdbcTemplate.update("""
                update interview_template set name = ?, status = ?, duration_minutes = 90, version = version + 1
                where id = ?
                """, name, status, template);
        jdbcTemplate.update("update interview_template_competency set weight = 1 where interview_template_id = ?",
                template);
        jdbcTemplate.update("delete from interview_template_question where interview_template_id = ?", template);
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

    void setApplicationStatus(Long application, String status) {
        jdbcTemplate.update("update candidate_application set status = ? where id = ?", status, application);
    }

    Long user(String firstName, String lastName, boolean active, String... roles) {
        Long id = jdbcTemplate.queryForObject("""
                insert into app_user (email, first_name, last_name, password_hash, must_change_password,
                    password_changed_at, tokens_valid_from, failed_login_attempts, active, version, created_at,
                    updated_at)
                values (?, ?, ?, 'not a hash', false, now(), now(), 0, ?, 0, now(), now())
                returning id
                """, Long.class, (firstName + "." + lastName + "@example.com").toLowerCase(), firstName, lastName,
                active);
        for (String role : roles) {
            jdbcTemplate.update("insert into app_user_role (user_id, role) values (?, ?)", id, role);
        }
        return id;
    }

    void setUserActive(Long user, boolean active) {
        jdbcTemplate.update("update app_user set active = ? where id = ?", active, user);
    }

    void deleteAll() {
        jdbcTemplate.update("delete from interview_question_follow_up");
        jdbcTemplate.update("delete from interview_question");
        jdbcTemplate.update("delete from interview_competency");
        jdbcTemplate.update("delete from hiring_decision");
        jdbcTemplate.update("delete from interview_hiring_manager");
        jdbcTemplate.update("delete from interview_interviewer");
        jdbcTemplate.update("delete from interview");
        jdbcTemplate.update("delete from candidate_application");
        jdbcTemplate.update("delete from candidate");
        jdbcTemplate.update("delete from interview_template_question");
        jdbcTemplate.update("delete from interview_template_competency");
        jdbcTemplate.update("delete from interview_template");
        jdbcTemplate.update("delete from question_version_follow_up");
        jdbcTemplate.update("delete from question_version");
        jdbcTemplate.update("delete from question");
        jdbcTemplate.update("delete from competency");
        jdbcTemplate.update("delete from engineering_role");
        jdbcTemplate.update("delete from seniority_level");
        jdbcTemplate.update("delete from audit_log");
        jdbcTemplate.update("delete from refresh_token");
        jdbcTemplate.update("delete from app_user_role");
        jdbcTemplate.update("delete from app_user");
    }

    private Long insertVersion(Long question, int number, String text, String... followUps) {
        Long id = jdbcTemplate.queryForObject("""
                insert into question_version (question_id, version_number, question_text, expected_answer,
                    rubric_score_1, rubric_score_2, rubric_score_3, rubric_score_4, rubric_score_5,
                    practical_scenario, created_at)
                values (?, ?, ?, 'Answer of ' || ?, 'One', 'Two', 'Three', 'Four', 'Five', 'Scenario', now())
                returning id
                """, Long.class, question, number, text, text);
        for (int position = 0; position < followUps.length; position++) {
            jdbcTemplate.update("""
                    insert into question_version_follow_up (question_version_id, position, text) values (?, ?, ?)
                    """, id, position, followUps[position]);
        }
        return id;
    }
}
