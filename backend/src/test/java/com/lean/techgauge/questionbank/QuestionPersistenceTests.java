package com.lean.techgauge.questionbank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lean.techgauge.TestcontainersConfiguration;
import com.lean.techgauge.common.PageQuery;
import jakarta.persistence.EntityManagerFactory;
import java.util.List;
import java.util.Set;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class QuestionPersistenceTests {

    private static final String RUBRIC = "'r1', 'r2', 'r3', 'r4', 'r5'";

    @Autowired
    private QuestionRepository repository;

    @Autowired
    private QuestionVersionRepository versions;

    @Autowired
    private QuestionService service;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private QuestionTestData data;
    private Long level;
    private Long competency;

    @BeforeEach
    void setUp() {
        data = new QuestionTestData(jdbcTemplate);
        level = data.seniorityLevel("SENIOR", 3, true);
        competency = data.competency("Java", true);
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    @ParameterizedTest
    @CsvSource({
            "'  ',   THEORETICAL, ADVANCED, DRAFT,   15,  1, ck_question_title",
            "Title,  ESSAY,       ADVANCED, DRAFT,   15,  1, ck_question_type",
            "Title,  CODING,      HARD,     DRAFT,   15,  1, ck_question_difficulty",
            "Title,  CODING,      BASIC,    DELETED, 15,  1, ck_question_status",
            "Title,  CODING,      BASIC,    DRAFT,   0,   1, ck_question_estimated_duration",
            "Title,  CODING,      BASIC,    DRAFT,   121, 1, ck_question_estimated_duration",
            "Title,  CODING,      BASIC,    DRAFT,   15,  0, ck_question_current_version_number"
    })
    void databaseRejectsInvalidQuestions(String title, String type, String difficulty, String status, int duration,
            int currentVersion, String expectedError) {
        assertThatThrownBy(() -> insertQuestion(title, competency, type, difficulty, status, duration, currentVersion))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(expectedError);
    }

    @Test
    void databaseRequiresExistingReferences() {
        assertThatThrownBy(() -> insertQuestion("Title", Long.MAX_VALUE, "CODING", "BASIC", "DRAFT", 15, 1))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_question_competency");

        Long question = insertQuestion("Title", competency, "CODING", "BASIC", "DRAFT", 15, 1);
        assertThatThrownBy(() -> jdbcTemplate.update(
                "insert into question_seniority_level (question_id, seniority_level_id) values (?, ?)",
                question, Long.MAX_VALUE))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_question_seniority_level_level");
    }

    @ParameterizedTest
    @CsvSource({"Java, ck_question_tag_format", "java memory, ck_question_tag_format", "-java, ck_question_tag_format",
            "java--memory, ck_question_tag_format", "java, pk_question_tag"})
    void databaseRejectsInvalidAndDuplicateTags(String tag, String expectedError) {
        Long question = insertQuestion("Title", competency, "CODING", "BASIC", "DRAFT", 15, 1);
        jdbcTemplate.update("insert into question_tag (question_id, tag) values (?, 'java')", question);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "insert into question_tag (question_id, tag) values (?, ?)", question, tag))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(expectedError);
    }

    @ParameterizedTest
    @CsvSource({
            "1, Text, Answer, '''r1'', ''r2'', ''r3'', ''r4'', ''r5''', uq_question_version_number",
            "0, Text, Answer, '''r1'', ''r2'', ''r3'', ''r4'', ''r5''', ck_question_version_number",
            "2, ' ',  Answer, '''r1'', ''r2'', ''r3'', ''r4'', ''r5''', ck_question_version_text",
            "2, Text, ' ',    '''r1'', ''r2'', ''r3'', ''r4'', ''r5''', ck_question_version_expected_answer",
            "2, Text, Answer, '''r1'', ''r2'', '' '',  ''r4'', ''r5''', ck_question_version_rubric"
    })
    void databaseRejectsInvalidVersions(int number, String text, String answer, String rubric, String expectedError) {
        Long question = insertQuestion("Title", competency, "CODING", "BASIC", "DRAFT", 15, 1);
        insertVersion(question, 1, "Text", "Answer", RUBRIC);

        assertThatThrownBy(() -> insertVersion(question, number, text, answer, rubric))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(expectedError);
    }

    @ParameterizedTest
    @CsvSource({"10, Follow-up, ck_question_version_follow_up_position", "0, ' ', ck_question_version_follow_up_text",
            "-1, Follow-up, ck_question_version_follow_up_position"})
    void databaseRejectsInvalidFollowUpQuestions(int position, String text, String expectedError) {
        Long question = insertQuestion("Title", competency, "CODING", "BASIC", "DRAFT", 15, 1);
        Long version = insertVersion(question, 1, "Text", "Answer", RUBRIC);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "insert into question_version_follow_up (question_version_id, position, text) values (?, ?, ?)",
                version, position, text))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(expectedError);
    }

    @Test
    void storesFollowUpQuestionsInOrder() {
        Long question = repository.saveAndFlush(new Question("Title", competency, QuestionType.CODING,
                QuestionDifficulty.BASIC, 15, Set.of(level), Set.of())).getId();
        QuestionContent content = new QuestionContent("Text", "Answer", List.of("1", "2", "3", "4", "5"), null,
                List.of("Second?", "First?", "Third?"));
        Long version = versions.saveAndFlush(new QuestionVersion(question, 1, content)).getId();

        assertThat(jdbcTemplate.queryForList(
                "select text from question_version_follow_up where question_version_id = ? order by position",
                String.class, version)).containsExactly("Second?", "First?", "Third?");
        assertThat(service.getVersion(question, version).followUpQuestions())
                .containsExactly("Second?", "First?", "Third?");
    }

    @Test
    void listsAPageWithABoundedNumberOfQueries() {
        for (int index = 0; index < 12; index++) {
            Long otherLevel = data.seniorityLevel("LEVEL" + index, index, true);
            repository.saveAndFlush(new Question("Question " + index, data.competency("Competency " + index, true),
                    QuestionType.CODING, QuestionDifficulty.BASIC, 15, Set.of(level, otherLevel),
                    Set.of("tag-" + index, "common")));
        }
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        assertThat(service.list(new QuestionFilter(null, null, null, null, null, null, null),
                new PageQuery(0, 100, null, null)).content()).hasSize(12)
                .allSatisfy(question -> assertThat(question.seniorityLevels()).hasSize(2));

        // Page, count, tags, seniority levels, competency lookup, seniority level lookup
        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(6);
    }

    private Long insertQuestion(String title, Long competencyId, String type, String difficulty, String status,
            int duration, int currentVersion) {
        Long id = jdbcTemplate.queryForObject("""
                insert into question (title, competency_id, question_type, difficulty, estimated_duration_minutes,
                    status, current_version_number, version, created_at, updated_at)
                values (?, ?, ?, ?, ?, ?, ?, 0, now(), now())
                returning id
                """, Long.class, title, competencyId, type, difficulty, duration, status, currentVersion);
        return id;
    }

    private Long insertVersion(Long question, int number, String text, String answer, String rubric) {
        Long id = jdbcTemplate.queryForObject("""
                insert into question_version (question_id, version_number, question_text, expected_answer,
                    rubric_score_1, rubric_score_2, rubric_score_3, rubric_score_4, rubric_score_5, created_at)
                values (?, ?, ?, ?, %s, now())
                returning id
                """.formatted(rubric), Long.class, question, number, text, answer);
        return id;
    }
}
