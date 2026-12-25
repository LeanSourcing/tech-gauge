package com.lean.techgauge.questionbank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockingDetails;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lean.techgauge.TestcontainersConfiguration;
import com.lean.techgauge.common.TestActors;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Changes committed by another request between the service checks and the database write. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class QuestionConcurrencyTests {

    private static final String NEW_VERSION = """
            {"version": 0, "content": {"questionText": "New text", "expectedAnswer": "Answer",
             "rubric": {"score1": "1", "score2": "2", "score3": "3", "score4": "4", "score5": "5"}}}
            """;

    private static final String NEW_VERSION_SQL = """
            insert into question_version (question_id, version_number, question_text, expected_answer,
                rubric_score_1, rubric_score_2, rubric_score_3, rubric_score_4, rubric_score_5, created_at)
            values (?, %d, %s, 'Answer', '1', '2', '3', '4', '5', now())""";

    @Autowired
    private MockMvc mockMvc;

    @MockitoSpyBean
    private QuestionRepository repository;

    @Autowired
    private QuestionVersionRepository versions;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private QuestionTestData data;
    private Long questionId;
    private Long level;
    private Long competency;

    @BeforeEach
    void setUp() {
        actors = new TestActors(jdbcTemplate);
        admin = actors.technicalAdministrator();
        data = new QuestionTestData(jdbcTemplate);
        level = data.seniorityLevel("SENIOR", 3, true);
        competency = data.competency("Java", true);
        questionId = repository.saveAndFlush(new Question("Garbage collection", competency, QuestionType.THEORETICAL,
                QuestionDifficulty.ADVANCED, 15, Set.of(level), Set.of())).getId();
        versions.saveAndFlush(new QuestionVersion(questionId, 1,
                new QuestionContent("Text", "Answer", List.of("1", "2", "3", "4", "5"), null, List.of())));
    }

    private TestActors actors;
    private String admin;

    @AfterEach
    void cleanUp() {
        data.deleteAll();
        actors.deleteAll();
    }

    @Test
    void rejectsANewVersionWhenAnotherChangeToTheQuestionCommitsFirst() throws Exception {
        beforeTheQuestionIsSaved("update question set version = version + 1 where id = ?");

        postNewVersion().andExpect(status().isConflict());
        assertThat(versionNumbers()).containsExactly(1);
    }

    @Test
    void rejectsANewVersionWhenAStatusChangeCommitsFirst() throws Exception {
        beforeTheQuestionIsSaved("update question set status = 'ACTIVE', version = version + 1 where id = ?");

        postNewVersion().andExpect(status().isConflict());
        assertThat(versionNumbers()).containsExactly(1);
        assertThat(jdbcTemplate.queryForObject(
                "select status from question where id = ?", String.class, questionId)).isEqualTo("ACTIVE");
    }

    @Test
    void rejectsAMetadataUpdateWhenANewVersionCommitsFirst() throws Exception {
        beforeTheQuestionIsSaved(NEW_VERSION_SQL.formatted(2, "'Other'")
                + "; update question set current_version_number = 2, version = version + 1 where id = ?");

        mockMvc.perform(put("/api/v1/questions/" + questionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "Renamed", "competencyId": "%s", "type": "THEORETICAL",
                                 "difficulty": "ADVANCED", "estimatedDurationMinutes": 15,
                                 "seniorityLevelIds": ["%s"], "version": 0}
                                """.formatted(competency, level))
                        .with(csrf())
                        .with(user(admin).roles("TECHNICAL_ADMIN")))
                .andExpect(status().isConflict());
        assertThat(versionNumbers()).containsExactly(1, 2);
        assertThat(jdbcTemplate.queryForObject(
                "select title from question where id = ?", String.class, questionId)).isEqualTo("Garbage collection");
    }

    @Test
    void rejectsANewVersionWhoseNumberWasTakenByAConcurrentVersion() throws Exception {
        // Simulates a concurrent request that stored version 2 without the question's version check
        beforeTheQuestionIsSaved(NEW_VERSION_SQL.formatted(2, "'Other'"));

        postNewVersion()
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A record with the same unique value already exists."));
        assertThat(versionNumbers()).containsExactly(1, 2);
        assertThat(jdbcTemplate.queryForObject(
                "select current_version_number from question where id = ?", Integer.class, questionId)).isOne();
    }

    private void beforeTheQuestionIsSaved(String concurrentSql) {
        doAnswer(invocation -> {
            TransactionTemplate transaction = new TransactionTemplate(transactionManager);
            transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            transaction.executeWithoutResult(status -> {
                for (String statement : concurrentSql.split(";")) {
                    jdbcTemplate.update(statement, questionId);
                }
            });
            // The spy delegates to the repository proxy through its default answer
            return mockingDetails(repository).getMockCreationSettings().getDefaultAnswer().answer(invocation);
        }).when(repository).saveAndFlush(any());
    }

    private org.springframework.test.web.servlet.ResultActions postNewVersion() throws Exception {
        return mockMvc.perform(post("/api/v1/questions/" + questionId + "/versions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(NEW_VERSION)
                .with(csrf())
                .with(user(admin).roles("TECHNICAL_ADMIN")));
    }

    private List<Integer> versionNumbers() {
        return jdbcTemplate.queryForList(
                "select version_number from question_version where question_id = ? order by version_number",
                Integer.class, questionId);
    }
}
