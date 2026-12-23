package com.lean.techgauge.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockingDetails;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lean.techgauge.TestcontainersConfiguration;
import com.lean.techgauge.common.ConflictException;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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

/**
 * Concurrent changes: the interview cannot change while an evaluation changes, a change of the same evaluation committed
 * in between is detected, and a second start is refused.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class EvaluationTransactionTests {

    @Autowired
    private MockMvc mockMvc;

    @MockitoSpyBean
    private EvaluationRepository repository;

    @Autowired
    private EvaluationService service;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private EvaluationTestData data;
    private EvaluationTestData.Setup setup;
    private Long interview;

    @BeforeEach
    void setUp() {
        data = new EvaluationTestData(jdbcTemplate);
        setup = data.standard();
        interview = data.interview(setup, "IN_PROGRESS", List.of(setup.grace()));
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    /** Each change the interviewer can make, from a saved draft at version 1 (start creates its own). */
    enum Change {
        START, SAVE, SUBMIT
    }

    @ParameterizedTest
    @EnumSource(Change.class)
    void keepsTheInterviewFromBeingCancelledWhileAnEvaluationChanges(Change change) throws Exception {
        Long evaluation = change == Change.START ? null : savedDraft();
        doAnswer(invocation -> {
            assertThatThrownBy(() -> inSeparateTransaction(() -> {
                jdbcTemplate.execute("set local lock_timeout = '200ms'");
                data.setInterviewStatus(interview, "CANCELLED");
            })).isInstanceOf(DataAccessException.class).hasMessageContaining("lock timeout");
            return delegate(invocation);
        }).when(repository).saveAndFlush(any());

        mockMvc.perform(request(change, evaluation)).andExpect(status().is2xxSuccessful());

        assertThat(data.interviewStatus(interview)).isEqualTo("IN_PROGRESS");
    }

    /**
     * The interview lock is shared, so it does not keep two changes of the same evaluation apart: the version does.
     * The change committed in between touches only a score, which must still increment the version.
     */
    @ParameterizedTest
    @EnumSource(value = Change.class, names = {"SAVE", "SUBMIT"})
    void rejectsAChangeWhenAnotherChangeOfTheEvaluationCommitsFirst(Change change) throws Exception {
        Long evaluation = savedDraft();
        AtomicBoolean first = new AtomicBoolean(true);
        doAnswer(invocation -> {
            if (first.getAndSet(false)) {
                inSeparateTransaction(() -> service.update(setup.grace(), evaluation, new UpdateEvaluationRequest(
                        Recommendation.NO, "Weak.", null, null,
                        List.of(new EvaluationScoreRequest(setup.java(), 1, null),
                                new EvaluationScoreRequest(setup.design(), 2, null)),
                        List.of(), 1L)));
            }
            return delegate(invocation);
        }).when(repository).saveAndFlush(any());

        mockMvc.perform(request(change, evaluation))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value(ConflictException.STALE_VERSION_TYPE.toString()));

        assertThat(jdbcTemplate.queryForObject("select version || ' ' || status from evaluation where id = ?",
                String.class, evaluation)).isEqualTo("2 DRAFT");
        assertThat(jdbcTemplate.queryForObject("select score from evaluation_score where evaluation_id = ? "
                + "and competency_id = ?", Integer.class, evaluation, setup.java())).isEqualTo(1);
    }

    @Test
    void refusesASecondEvaluationStartedConcurrently() throws Exception {
        doAnswer(invocation -> {
            inSeparateTransaction(() -> jdbcTemplate.update("""
                    insert into evaluation (interview_id, interviewer_user_id, status, version, created_at, updated_at)
                    values (?, ?, 'DRAFT', 0, now(), now())
                    """, interview, setup.grace()));
            return delegate(invocation);
        }).when(repository).saveAndFlush(any());

        mockMvc.perform(as(post("/api/v1/interviews/" + interview + "/evaluations")))
                .andExpect(status().isConflict());

        assertThat(jdbcTemplate.queryForObject("select count(*) from evaluation", Integer.class)).isOne();
    }

    /** A complete draft at version 1: Java 2, System Design 2, NO. */
    private Long savedDraft() throws Exception {
        Long evaluation = start();
        mockMvc.perform(as(put("/api/v1/evaluations/" + evaluation)).content("""
                {"recommendation": "NO", "generalFeedback": "Weak.", "scores": [
                    {"competencyId": %d, "score": 2}, {"competencyId": %d, "score": 2}], "version": 0}
                """.formatted(setup.java(), setup.design()))).andExpect(status().isOk());
        return evaluation;
    }

    /** Saving changes the Java score to 3. */
    private MockHttpServletRequestBuilder request(Change change, Long evaluation) {
        return switch (change) {
            case START -> as(post("/api/v1/interviews/" + interview + "/evaluations"));
            case SAVE -> as(put("/api/v1/evaluations/" + evaluation)).content("""
                    {"recommendation": "NO", "generalFeedback": "Weak.", "scores": [
                        {"competencyId": %d, "score": 3}, {"competencyId": %d, "score": 2}], "version": 1}
                    """.formatted(setup.java(), setup.design()));
            case SUBMIT -> as(post("/api/v1/evaluations/" + evaluation + "/submit")).content("{\"version\": 1}");
        };
    }

    private Long start() throws Exception {
        String body = mockMvc.perform(as(post("/api/v1/interviews/" + interview + "/evaluations")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.parse(body).read("$.id", Long.class);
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

    private MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request) {
        return request.contentType(MediaType.APPLICATION_JSON)
                .with(csrf())
                .with(user(String.valueOf(setup.grace())).roles("INTERVIEWER"));
    }
}
