package com.lean.techgauge.template;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lean.techgauge.TestcontainersConfiguration;
import java.util.List;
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

/** The database rules of migration 009, checked without the service. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class InterviewTemplatePersistenceTests {

    @Autowired
    private InterviewTemplateRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private TemplateTestData data;
    private Long role;
    private Long competency;
    private Long question;

    @BeforeEach
    void setUp() {
        data = new TemplateTestData(jdbcTemplate);
        role = data.role("Senior Java Developer", data.seniorityLevel("SENIOR"), true);
        competency = data.competency("Java", true);
        question = data.question("Garbage collection", competency, "ACTIVE");
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    @ParameterizedTest
    @CsvSource({
            "'  ',  60,  DRAFT, ck_interview_template_name",
            "Name,  14,  DRAFT, ck_interview_template_duration",
            "Name,  481, DRAFT, ck_interview_template_duration",
            "Name,  60,  DONE,  ck_interview_template_status"
    })
    void databaseRejectsInvalidTemplates(String name, int duration, String status, String expectedError) {
        assertThatThrownBy(() -> insertTemplate(name, role, duration, status))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(expectedError);
    }

    @Test
    void databaseRequiresAnExistingRole() {
        assertThatThrownBy(() -> insertTemplate("Name", Long.MAX_VALUE, 60, "DRAFT"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_interview_template_engineering_role");
    }

    @Test
    void databaseAllowsAnArchivedNameToBeReusedButNotTwoCurrentOnes() {
        insertTemplate("Screening", role, 60, "ARCHIVED");
        insertTemplate("screening", role, 60, "ACTIVE");

        assertThatThrownBy(() -> insertTemplate("SCREENING", role, 60, "DRAFT"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_interview_template_current_name");
        assertThat(repository.count()).isEqualTo(2);
    }

    @ParameterizedTest
    @CsvSource({
            "0,   false, ,  ck_interview_template_competency_weight",
            "101, false, ,  ck_interview_template_competency_weight",
            "50,  false, 3, ck_interview_template_competency_minimum_score",
            "50,  true,  6, ck_interview_template_competency_minimum_score"
    })
    void databaseRejectsInvalidCompetencies(int weight, boolean mandatory, Integer minimumScore, String expectedError) {
        Long template = insertTemplate("Screening", role, 60, "DRAFT");
        assertThatThrownBy(() -> insertCompetency(template, competency, weight, mandatory, minimumScore))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(expectedError);
    }

    @Test
    void databaseAllowsACompetencyOnlyOncePerTemplate() {
        Long template = insertTemplate("Screening", role, 60, "DRAFT");
        insertCompetency(template, competency, 50, false, null);

        assertThatThrownBy(() -> insertCompetency(template, competency, 50, false, null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("pk_interview_template_competency");
    }

    @Test
    void databaseRequiresTheSelectedVersionToBelongToTheQuestion() {
        Long template = insertTemplate("Screening", role, 60, "DRAFT");
        Long other = data.question("Virtual threads", competency, "ACTIVE");

        assertThatThrownBy(() -> insertQuestion(template, question, data.versionId(other, 1), null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_interview_template_question_version");
    }

    @Test
    void databaseKeepsASelectedVersionFromBeingDeleted() {
        Long template = insertTemplate("Screening", role, 60, "DRAFT");
        Long version = data.versionId(question, 1);
        insertQuestion(template, question, version, null);

        assertThatThrownBy(() -> jdbcTemplate.update("delete from question_version where id = ?", version))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_interview_template_question_version");
    }

    @Test
    void databaseAllowsAQuestionOnlyOncePerTemplateAndChecksTheAllocatedDuration() {
        Long template = insertTemplate("Screening", role, 60, "DRAFT");
        Long version = data.versionId(question, 1);
        insertQuestion(template, question, version, 120);

        assertThatThrownBy(() -> insertQuestion(template, question, version, null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("pk_interview_template_question");
        Long other = data.question("Virtual threads", competency, "ACTIVE");
        for (int minutes : List.of(0, 121)) {
            assertThatThrownBy(() -> insertQuestion(template, other, data.versionId(other, 1), minutes))
                    .isInstanceOf(DataIntegrityViolationException.class)
                    .hasMessageContaining("ck_interview_template_question_allocated_duration");
        }
    }

    private Long insertTemplate(String name, Long engineeringRole, int duration, String status) {
        return jdbcTemplate.queryForObject("""
                insert into interview_template
                    (name, engineering_role_id, duration_minutes, status, version, created_at, updated_at)
                values (?, ?, ?, ?, 0, now(), now())
                returning id
                """, Long.class, name, engineeringRole, duration, status);
    }

    private void insertCompetency(Long template, Long competencyId, int weight, boolean mandatory,
            Integer minimumScore) {
        jdbcTemplate.update("""
                insert into interview_template_competency
                    (interview_template_id, competency_id, weight, mandatory, minimum_score, display_order)
                values (?, ?, ?, ?, ?, 0)
                """, template, competencyId, weight, mandatory, minimumScore);
    }

    private void insertQuestion(Long template, Long questionId, Long versionId, Integer minutes) {
        jdbcTemplate.update("""
                insert into interview_template_question
                    (interview_template_id, question_id, question_version_id, allocated_duration_minutes, display_order)
                values (?, ?, ?, ?, 0)
                """, template, questionId, versionId, minutes);
    }
}
