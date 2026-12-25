package com.lean.techgauge.interview;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lean.techgauge.TestcontainersConfiguration;
import com.lean.techgauge.common.PageQuery;
import jakarta.persistence.EntityManagerFactory;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** The database rules of migration 013, checked without the service, and the number of queries of reads. */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@Import(TestcontainersConfiguration.class)
class InterviewPersistenceTests {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private InterviewService service;

    @Autowired
    private InterviewerWorkspaceService workspaceService;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private InterviewTestData data;
    private InterviewTestData.Setup setup;
    private Long hr;

    @BeforeEach
    void setUp() {
        data = new InterviewTestData(jdbcTemplate);
        setup = data.standard();
        hr = data.user("Linus", "Hr", true, "HR");
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    @ParameterizedTest
    @CsvSource({
            "' ',              45,  DRAFT,     false, ck_interview_template_name",
            "Senior Developer, 14,  DRAFT,     false, ck_interview_duration",
            "Senior Developer, 481, DRAFT,     false, ck_interview_duration",
            "Senior Developer, 45,  PLANNED,   true,  ck_interview_status",
            "Senior Developer, 45,  SCHEDULED, false, ck_interview_scheduled_at",
            "Senior Developer, 45,  COMPLETED, false, ck_interview_scheduled_at"
    })
    void databaseRejectsInvalidInterviews(String templateName, int duration, String status, boolean withTime,
            String expectedError) {
        assertThatThrownBy(() -> insertInterview(setup.candidate(), templateName, duration, status, withTime))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(expectedError);
    }

    @Test
    void databaseAllowsADraftOrACancelledDraftWithoutATime() {
        insertInterview(setup.candidate(), "Senior Developer", 45, "DRAFT");
        insertInterview(setup.candidate(), "Senior Developer", 45, "CANCELLED");

        assertThat(jdbcTemplate.queryForObject("select count(*) from interview", Integer.class)).isEqualTo(2);
    }

    @Test
    void databaseRequiresTheApplicationOfTheInterviewsCandidate() {
        Long other = data.candidate("Charles Babbage", "charles@example.com");

        assertThatThrownBy(() -> insertInterview(other, "Senior Developer", 45, "DRAFT"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_interview_candidate_application");
    }

    @Test
    void databaseAssignsAHiringManagerOnlyOncePerInterviewAndOnlyAnExistingUser() {
        Long interview = insertInterview(setup.candidate(), "Senior Developer", 45, "DRAFT");
        jdbcTemplate.update("insert into interview_hiring_manager (interview_id, user_id) values (?, ?)", interview,
                setup.interviewer());

        assertThatThrownBy(() -> jdbcTemplate.update(
                "insert into interview_hiring_manager (interview_id, user_id) values (?, ?)", interview,
                setup.interviewer()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("pk_interview_hiring_manager");
        assertThatThrownBy(() -> jdbcTemplate.update(
                "insert into interview_hiring_manager (interview_id, user_id) values (?, ?)", interview,
                Long.MAX_VALUE - 1))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_interview_hiring_manager_user");
        assertThatThrownBy(() -> jdbcTemplate.update(
                "insert into interview_hiring_manager (interview_id, user_id) values (?, ?)", Long.MAX_VALUE - 1,
                setup.interviewer()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_interview_hiring_manager_interview");
        assertThat(jdbcTemplate.queryForObject(
                "select assigned_at is not null from interview_hiring_manager where interview_id = ?", Boolean.class,
                interview)).isTrue();
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from pg_indexes where indexname = 'ix_interview_hiring_manager_user'",
                Integer.class)).isOne();
    }

    @Test
    void databaseAssignsAUserOnlyOncePerInterview() {
        Long interview = insertInterview(setup.candidate(), "Senior Developer", 45, "DRAFT");
        jdbcTemplate.update("insert into interview_interviewer (interview_id, user_id) values (?, ?)", interview,
                setup.interviewer());

        assertThatThrownBy(() -> jdbcTemplate.update(
                "insert into interview_interviewer (interview_id, user_id) values (?, ?)", interview,
                setup.interviewer()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("pk_interview_interviewer");
        assertThat(jdbcTemplate.queryForObject(
                "select assigned_at is not null from interview_interviewer where interview_id = ?", Boolean.class,
                interview)).isTrue();
    }

    @Test
    void databaseKeepsEachQuestionInOneOfTheInterviewsCompetencies() {
        Long interview = insertInterview(setup.candidate(), "Senior Developer", 45, "DRAFT");
        jdbcTemplate.update("""
                insert into interview_competency (interview_id, competency_id, competency_name, competency_category,
                    weight, mandatory, display_order)
                values (?, ?, 'Java and JVM', 'BACKEND', 100, false, 0)
                """, interview, setup.java());

        assertThatThrownBy(() -> insertQuestion(interview, setup.designQuestion(), setup.design()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_interview_question_competency");
        insertQuestion(interview, setup.jvmQuestion(), setup.java());
        assertThat(jdbcTemplate.queryForObject("select count(*) from interview_question", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void theCopiedQuestionVersionsCannotBeDeleted() {
        Long interview = insertInterview(setup.candidate(), "Senior Developer", 45, "DRAFT");
        jdbcTemplate.update("""
                insert into interview_competency (interview_id, competency_id, competency_name, competency_category,
                    weight, mandatory, display_order)
                values (?, ?, 'Java and JVM', 'BACKEND', 100, false, 0)
                """, interview, setup.java());
        insertQuestion(interview, setup.jvmQuestion(), setup.java());
        jdbcTemplate.update("delete from interview_template_question");
        jdbcTemplate.update("delete from question_version_follow_up");

        assertThatThrownBy(() -> jdbcTemplate.update("delete from question_version where question_id = ?",
                setup.jvmQuestion()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_interview_question_version");
    }

    @Test
    void listsAPageWithABoundedNumberOfQueries() {
        Long another = data.user("Alan", "Turing", true, "INTERVIEWER");
        for (int index = 0; index < 12; index++) {
            Long candidate = data.candidate("Candidate " + index, "candidate" + index + "@example.com");
            Long application = data.application(candidate, setup.role(), "NEW");
            service.create(new CreateInterviewRequest(application, setup.template(),
                    Instant.now().plus(index + 1, ChronoUnit.DAYS), null, List.of(setup.interviewer(), another)), hr);
        }
        Statistics statistics = statistics();

        assertThat(service.list(null, null, null, null, null, new PageQuery(0, 100, null, null)).content())
                .hasSize(12)
                .allSatisfy(interview -> assertThat(interview.interviewers()).hasSize(2));

        // Page, count, the interviewers of the page, the candidate, role and user lookups
        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(6);
    }

    @Test
    void readsTheDetailsWithABoundedNumberOfQueries() {
        Long id = service.create(new CreateInterviewRequest(setup.application(), setup.template(), null, null,
                List.of(setup.interviewer())), hr).id();
        Statistics statistics = statistics();

        InterviewResponse interview = service.get(id);

        assertThat(interview.competencies()).hasSize(2);
        assertThat(interview.questions()).extracting(InterviewQuestionResponse::title)
                .containsExactly("JVM memory model", "Design a rate limiter");
        // HR's details never load the copied content
        assertThat(statistics.getEntityStatistics(InterviewQuestion.class.getName()).getLoadCount()).isZero();
        assertThat(statistics.getCollectionStatistics(InterviewQuestion.class.getName() + ".followUpQuestions")
                .getLoadCount()).isZero();
        // The interview, its interviewers, hiring managers (Step 43), competencies and questions, the candidate, role
        // and user lookups (the interviewers and hiring managers in one)
        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(8);
    }

    @Test
    void listsAnInterviewersPageWithABoundedNumberOfQueries() {
        Long another = data.user("Alan", "Turing", true, "INTERVIEWER");
        for (int index = 0; index < 12; index++) {
            Long candidate = data.candidate("Candidate " + index, "candidate" + index + "@example.com");
            Long application = data.application(candidate, setup.role(), "NEW");
            scheduled(application, List.of(setup.interviewer(), another), index + 1);
        }
        Statistics statistics = statistics();

        assertThat(workspaceService.assignedTo(setup.interviewer(), null, new PageQuery(0, 100, null, null))
                .content())
                .hasSize(12)
                .allSatisfy(interview -> assertThat(interview.interviewers()).hasSize(2));

        // Page, count, the interviewers of the page, the candidate, role and user lookups
        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(6);
    }

    @Test
    void readsTheWorkspaceWithABoundedNumberOfQueries() {
        Long id = scheduled(setup.application(), List.of(setup.interviewer()), 1);
        Statistics statistics = statistics();

        InterviewWorkspaceResponse workspace = workspaceService.workspace(setup.interviewer(), id);

        assertThat(workspace.questions()).extracting(WorkspaceQuestionResponse::followUpQuestions)
                .containsExactly(List.of("A follow-up"), List.of());
        // The interview, its interviewers, competencies, questions and their follow-ups (one batch), the candidate,
        // role and user lookups, and the audit entry of the read (AUD-02)
        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(9);
    }

    private Long scheduled(Long application, List<Long> interviewers, int daysAhead) {
        Long id = service.create(new CreateInterviewRequest(application, setup.template(),
                Instant.now().plus(daysAhead, ChronoUnit.DAYS), null, interviewers), hr).id();
        service.changeStatus(id, new ChangeInterviewStatusRequest(InterviewStatus.SCHEDULED, 0L), hr);
        return id;
    }

    private Statistics statistics() {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        return statistics;
    }

    private Long insertInterview(Long candidate, String templateName, int duration, String status) {
        return insertInterview(candidate, templateName, duration, status, false);
    }

    private Long insertInterview(Long candidate, String templateName, int duration, String status,
            boolean withTime) {
        return jdbcTemplate.queryForObject("""
                insert into interview (candidate_id, candidate_application_id, engineering_role_id,
                    interview_template_id, template_name, template_version, scheduled_at, duration_minutes, status,
                    version, created_at, updated_at)
                values (?, ?, ?, ?, ?, 3, case when ? then now() end, ?, ?, 0, now(), now())
                returning id
                """, Long.class, candidate, setup.application(), setup.role(), setup.template(), templateName,
                withTime, duration, status);
    }

    private void insertQuestion(Long interview, Long question, Long competency) {
        jdbcTemplate.update("""
                insert into interview_question (interview_id, question_id, question_version_id,
                    question_version_number, competency_id, title, question_type, difficulty,
                    estimated_duration_minutes, question_text, expected_answer, rubric_score_1, rubric_score_2,
                    rubric_score_3, rubric_score_4, rubric_score_5, display_order)
                values (?, ?, ?, 1, ?, 'Title', 'CODING', 'BASIC', 10, 'Text', 'Answer', 'One', 'Two', 'Three',
                    'Four', 'Five', 0)
                """, interview, question, data.versionId(question, 1), competency);
    }
}
