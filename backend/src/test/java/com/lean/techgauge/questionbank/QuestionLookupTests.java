package com.lean.techgauge.questionbank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lean.techgauge.TestcontainersConfiguration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** The public read access other modules use, such as interview templates. It never gives the content. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class QuestionLookupTests {

    private static final Long UNKNOWN = Long.valueOf(Long.MAX_VALUE - 1);

    @Autowired
    private QuestionLookup lookup;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private QuestionTestData data;
    private Long java;

    @BeforeEach
    void setUp() {
        data = new QuestionTestData(jdbcTemplate);
        java = data.competency("Java", true);
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    @Test
    void findsQuestionsWithTheirCurrentVersionAndLeavesOutUnknownOnes() {
        Long gc = question("Garbage collection", 2);
        Long threads = question("Virtual threads", 1);

        assertThat(lookup.findAll(List.of(gc, threads, gc, UNKNOWN)))
                .containsOnlyKeys(gc, threads)
                .hasEntrySatisfying(gc, question -> assertThat(question).isEqualTo(new QuestionReference(gc,
                        "Garbage collection", java, QuestionType.CODING, QuestionDifficulty.EXPERT, 20,
                        QuestionStatus.ACTIVE, versionId(gc, 2), 2)))
                .hasEntrySatisfying(threads, question -> assertThat(question.currentVersionId())
                        .isEqualTo(versionId(threads, 1)));
        assertThat(lookup.findAll(List.of())).isEmpty();
    }

    @Test
    void findsVersionsByIdAndLeavesOutUnknownOnes() {
        Long gc = question("Garbage collection", 2);
        Long first = versionId(gc, 1);

        assertThat(lookup.findVersions(List.of(first, UNKNOWN)))
                .containsOnlyKeys(first)
                .containsValue(new QuestionVersionReference(first, gc, 1));
        assertThat(lookup.findVersions(List.of())).isEmpty();
    }

    @Test
    void failsClearlyWhenAQuestionHasLostItsCurrentVersion() {
        Long gc = question("Garbage collection", 1);
        jdbcTemplate.update("update question set current_version_number = 2 where id = ?", gc);

        assertThatThrownBy(() -> lookup.findAll(List.of(gc)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Question %d has no version 2".formatted(gc));
    }

    /** An active question with the given number of versions; the last one is current. */
    private Long question(String title, int versions) {
        Long id = jdbcTemplate.queryForObject("""
                insert into question (title, competency_id, question_type, difficulty, estimated_duration_minutes,
                    status, current_version_number, version, created_at, updated_at)
                values (?, ?, 'CODING', 'EXPERT', 20, 'ACTIVE', ?, 0, now(), now())
                returning id
                """, Long.class, title, java, versions);
        for (int number = 1; number <= versions; number++) {
            jdbcTemplate.update("""
                    insert into question_version (question_id, version_number, question_text, expected_answer,
                        rubric_score_1, rubric_score_2, rubric_score_3, rubric_score_4, rubric_score_5, created_at)
                    values (?, ?, 'Text', 'Answer', 'One', 'Two', 'Three', 'Four', 'Five', now())
                    """, id, number);
        }
        return id;
    }

    private Long versionId(Long question, int number) {
        return jdbcTemplate.queryForObject(
                "select id from question_version where question_id = ? and version_number = ?",
                Long.class, question, number);
    }
}
