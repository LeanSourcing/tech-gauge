package com.lean.techgauge.evaluation;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Creates the rows of other modules directly, because their repositories are not visible to this module. Interviews
 * are inserted with their status, copied competencies and copied questions (one per competency, for the question
 * marks of migration 017). Public for the report's tests (Step 43), which build on the same evaluations.
 */
public final class EvaluationTestData {

    private final JdbcTemplate jdbcTemplate;

    public EvaluationTestData(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Two competencies (Java weighted 60, mandatory with a minimum of 3; System Design 40), a question of each, a
     * template and an application they are copied from, and two interviewers.
     */
    public record Setup(Long role, Long java, Long design, Long template, Long candidate, Long application, Long grace,
            Long barbara, Long javaQuestion, Long designQuestion) {
    }

    public Setup standard() {
        Long seniority = jdbcTemplate.queryForObject("""
                insert into seniority_level (code, name, display_order, active, version, created_at, updated_at)
                values ('SENIOR', 'Senior', 1, true, 0, now(), now())
                returning id
                """, Long.class);
        Long role = jdbcTemplate.queryForObject("""
                insert into engineering_role
                    (name, seniority_level_id, default_duration_minutes, active, version, created_at, updated_at)
                values ('Senior Software Developer', ?, 60, true, 0, now(), now())
                returning id
                """, Long.class, seniority);
        Long java = competency("Java and JVM", "BACKEND");
        Long design = competency("System Design", "ARCHITECTURE");
        Long template = jdbcTemplate.queryForObject("""
                insert into interview_template
                    (name, engineering_role_id, duration_minutes, status, version, created_at, updated_at)
                values ('Senior Developer', ?, 60, 'ACTIVE', 1, now(), now())
                returning id
                """, Long.class, role);
        Long candidate = jdbcTemplate.queryForObject("""
                insert into candidate (full_name, email, version, created_at, updated_at)
                values ('Ada Lovelace', 'ada@example.com', 0, now(), now())
                returning id
                """, Long.class);
        Long application = jdbcTemplate.queryForObject("""
                insert into candidate_application
                    (candidate_id, engineering_role_id, applied_on, status, created_at, updated_at)
                values (?, ?, current_date, 'IN_PROCESS', now(), now())
                returning id
                """, Long.class, candidate, role);
        return new Setup(role, java, design, template, candidate, application,
                user("Grace", "Hopper", "INTERVIEWER"), user("Barbara", "Liskov", "INTERVIEWER"),
                question("Garbage collection", java), question("Design a URL shortener", design));
    }

    /** An active question with version 1. */
    Long question(String title, Long competency) {
        Long id = jdbcTemplate.queryForObject("""
                insert into question (title, competency_id, question_type, difficulty, estimated_duration_minutes,
                    status, current_version_number, version, created_at, updated_at)
                values (?, ?, 'THEORETICAL', 'ADVANCED', 15, 'ACTIVE', 1, 0, now(), now())
                returning id
                """, Long.class, title, competency);
        jdbcTemplate.update("""
                insert into question_version (question_id, version_number, question_text, expected_answer,
                    rubric_score_1, rubric_score_2, rubric_score_3, rubric_score_4, rubric_score_5, created_at)
                values (?, 1, 'Text', 'Answer', 'One', 'Two', 'Three', 'Four', 'Five', now())
                """, id);
        return id;
    }

    Long competency(String name, String category) {
        return jdbcTemplate.queryForObject("""
                insert into competency (name, category, evaluation_criteria, active, version, created_at, updated_at)
                values (?, ?, 'Criteria', true, 0, now(), now())
                returning id
                """, Long.class, name, category);
    }

    public Long user(String firstName, String lastName, String... roles) {
        Long id = jdbcTemplate.queryForObject("""
                insert into app_user (email, first_name, last_name, password_hash, must_change_password,
                    password_changed_at, tokens_valid_from, failed_login_attempts, active, version, created_at,
                    updated_at)
                values (?, ?, ?, 'not a hash', false, now(), now(), 0, true, 0, now(), now())
                returning id
                """, Long.class, (firstName + "." + lastName + "@example.com").toLowerCase(), firstName, lastName);
        for (String role : roles) {
            jdbcTemplate.update("insert into app_user_role (user_id, role) values (?, ?)", id, role);
        }
        return id;
    }

    /**
     * An interview in the given status with the setup's two competencies (Java first) and the interviewers, without
     * questions: its competencies are scored by hand (D6).
     */
    public Long interview(Setup setup, String status, List<Long> interviewers) {
        return interview(setup, status, interviewers, false);
    }

    /**
     * Like {@link #interview(Setup, String, List)}, with a question of each competency (the design question first):
     * its competency scores are calculated from the questions' scores (D1).
     */
    public Long interviewWithQuestions(Setup setup, String status, List<Long> interviewers) {
        return interview(setup, status, interviewers, true);
    }

    private Long interview(Setup setup, String status, List<Long> interviewers, boolean withQuestions) {
        Long id = jdbcTemplate.queryForObject("""
                insert into interview (candidate_id, candidate_application_id, engineering_role_id,
                    interview_template_id, template_name, template_version, scheduled_at, duration_minutes, status,
                    version, created_at, updated_at)
                values (?, ?, ?, ?, 'Senior Developer', 1, now() + interval '1 day', 60, ?, 2, now(), now())
                returning id
                """, Long.class, setup.candidate(), setup.application(), setup.role(), setup.template(), status);
        jdbcTemplate.update("""
                insert into interview_competency (interview_id, competency_id, competency_name, competency_category,
                    weight, mandatory, minimum_score, display_order)
                values (?, ?, 'Java and JVM', 'BACKEND', 60, true, 3, 0),
                       (?, ?, 'System Design', 'ARCHITECTURE', 40, false, null, 1)
                """, id, setup.java(), id, setup.design());
        // The design question first: a template may order its questions differently from its competencies
        if (withQuestions) {
            jdbcTemplate.update("""
                    insert into interview_question (interview_id, question_id, question_version_id,
                        question_version_number, competency_id, title, question_type, difficulty,
                        estimated_duration_minutes, question_text, expected_answer, rubric_score_1, rubric_score_2,
                        rubric_score_3, rubric_score_4, rubric_score_5, display_order)
                    select ?, v.question_id, v.id, 1, q.competency_id, q.title, q.question_type, q.difficulty, 15,
                        v.question_text, v.expected_answer, 'One', 'Two', 'Three', 'Four', 'Five',
                        case when q.id = ? then 0 else 1 end
                    from question q join question_version v on v.question_id = q.id
                    where q.id in (?, ?)
                    """, id, setup.designQuestion(), setup.javaQuestion(), setup.designQuestion());
        }
        for (Long interviewer : interviewers) {
            jdbcTemplate.update("insert into interview_interviewer (interview_id, user_id) values (?, ?)", id,
                    interviewer);
        }
        return id;
    }

    /** Copies a question of one of the interview's competencies into the interview, at the given place. */
    void addQuestion(Long interview, Long question, int displayOrder) {
        jdbcTemplate.update("""
                insert into interview_question (interview_id, question_id, question_version_id,
                    question_version_number, competency_id, title, question_type, difficulty,
                    estimated_duration_minutes, question_text, expected_answer, rubric_score_1, rubric_score_2,
                    rubric_score_3, rubric_score_4, rubric_score_5, display_order)
                select ?, v.question_id, v.id, 1, q.competency_id, q.title, q.question_type, q.difficulty, 15,
                    v.question_text, v.expected_answer, 'One', 'Two', 'Three', 'Four', 'Five', ?
                from question q join question_version v on v.question_id = q.id
                where q.id = ?
                """, interview, displayOrder, question);
    }

    public void setInterviewStatus(Long interview, String status) {
        jdbcTemplate.update("update interview set status = ?, version = version + 1 where id = ?", status,
                interview);
    }

    String interviewStatus(Long interview) {
        return jdbcTemplate.queryForObject("select status from interview where id = ?", String.class, interview);
    }

    public void deleteAll() {
        jdbcTemplate.update("delete from evaluation_question");
        jdbcTemplate.update("delete from evaluation_score");
        jdbcTemplate.update("delete from evaluation");
        jdbcTemplate.update("delete from interview_question_follow_up");
        jdbcTemplate.update("delete from interview_question");
        jdbcTemplate.update("delete from interview_competency");
        jdbcTemplate.update("delete from hiring_decision");
        jdbcTemplate.update("delete from interview_hiring_manager");
        jdbcTemplate.update("delete from interview_interviewer");
        jdbcTemplate.update("delete from interview");
        jdbcTemplate.update("delete from candidate_application");
        jdbcTemplate.update("delete from candidate");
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
}
