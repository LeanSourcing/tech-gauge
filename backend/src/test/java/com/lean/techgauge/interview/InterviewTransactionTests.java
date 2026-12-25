package com.lean.techgauge.interview;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockingDetails;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lean.techgauge.TestcontainersConfiguration;
import com.lean.techgauge.common.ConflictException;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Interview creation is one transaction, and changes committed by others in the meantime are detected. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class InterviewTransactionTests {

    private static final String PATH = "/api/v1/interviews";
    private static final List<String> INTERVIEW_TABLES = List.of("interview", "interview_interviewer",
            "interview_competency", "interview_question", "interview_question_follow_up");

    @Autowired
    private MockMvc mockMvc;

    @MockitoSpyBean
    private InterviewRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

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

    /**
     * The interviewers are written last, after the interview and its questions. Users are never deleted by the
     * application; deleting one here stands in for any failure of that last write. What this test checks is that
     * nothing is written. The 500 is incidental: today the handler reports foreign key violations as defects, and a
     * later change to report them as 409 would not be a regression.
     */
    @Test
    void writesNothingWhenTheLastPartOfTheInterviewCannotBeSaved() throws Exception {
        doAnswer(invocation -> {
            inSeparateTransaction(() -> {
                jdbcTemplate.update("delete from app_user_role where user_id = ?", setup.interviewer());
                jdbcTemplate.update("delete from app_user where id = ?", setup.interviewer());
            });
            return delegate(invocation);
        }).when(repository).saveAndFlush(any());

        mockMvc.perform(asHr(post(PATH)).content(createBody()))
                .andExpect(status().isInternalServerError());

        for (String table : INTERVIEW_TABLES) {
            assertThat(jdbcTemplate.queryForObject("select count(*) from " + table, Integer.class))
                    .as(table).isZero();
        }
    }

    @Test
    void keepsTheApplicationAndTheTemplateFromChangingUntilTheInterviewIsCommitted() throws Exception {
        doAnswer(invocation -> {
            assertThatThrownBy(() -> inSeparateTransaction(() -> {
                jdbcTemplate.execute("set local lock_timeout = '200ms'");
                jdbcTemplate.update("update candidate set version = version + 1 where id = ?", setup.candidate());
            })).isInstanceOf(DataAccessException.class).hasMessageContaining("lock timeout");
            assertThatThrownBy(() -> inSeparateTransaction(() -> {
                jdbcTemplate.execute("set local lock_timeout = '200ms'");
                jdbcTemplate.update("update interview_template set version = version + 1 where id = ?",
                        setup.template());
            })).isInstanceOf(DataAccessException.class).hasMessageContaining("lock timeout");
            return delegate(invocation);
        }).when(repository).saveAndFlush(any());

        mockMvc.perform(asHr(post(PATH)).content(createBody()))
                .andExpect(status().isCreated());

        assertThat(jdbcTemplate.queryForObject("select version from candidate where id = ?", Long.class,
                setup.candidate())).isZero();
        assertThat(jdbcTemplate.queryForObject("select count(*) from interview_question", Integer.class))
                .isEqualTo(2);
    }

    @Test
    void rejectsAStatusChangeWhenAnotherChangeCommitsFirst() throws Exception {
        String created = mockMvc.perform(asHr(post(PATH)).content(createBody()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Long id = JsonPath.parse(created).read("$.id", Long.class);
        doAnswer(invocation -> {
            inSeparateTransaction(() -> jdbcTemplate.update(
                    "update interview set version = version + 1 where id = ?", id));
            return delegate(invocation);
        }).when(repository).saveAndFlush(any());

        mockMvc.perform(asHr(patch(PATH + "/" + id + "/status")).content("""
                        {"status": "CANCELLED", "version": 0}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value(ConflictException.STALE_VERSION_TYPE.toString()));
        assertThat(jdbcTemplate.queryForObject("select status from interview where id = ?", String.class, id))
                .isEqualTo("DRAFT");
    }

    private String createBody() {
        return """
                {"candidateApplicationId": %d, "interviewTemplateId": %d, "interviewerIds": [%d]}
                """.formatted(setup.application(), setup.template(), setup.interviewer());
    }

    /** The spy delegates to the repository proxy through its default answer. */
    private Object delegate(InvocationOnMock invocation) throws Throwable {
        return mockingDetails(repository).getMockCreationSettings().getDefaultAnswer().answer(invocation);
    }

    private void inSeparateTransaction(Runnable action) {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transaction.executeWithoutResult(status -> action.run());
    }

    private MockHttpServletRequestBuilder asHr(MockHttpServletRequestBuilder request) {
        return request.contentType(MediaType.APPLICATION_JSON)
                .with(csrf())
                .with(user(String.valueOf(hr)).roles("HR"));
    }
}
