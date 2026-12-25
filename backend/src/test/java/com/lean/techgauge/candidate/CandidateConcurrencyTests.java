package com.lean.techgauge.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mockingDetails;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lean.techgauge.TestcontainersConfiguration;
import com.lean.techgauge.common.ConflictException;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Changes committed by another request between the service checks and the database write. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CandidateConcurrencyTests {

    private static final String PATH = "/api/v1/candidates";

    @Autowired
    private MockMvc mockMvc;

    @MockitoSpyBean
    private CandidateRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private CandidateTestData data;
    private Long role;
    private Long hr;

    @BeforeEach
    void setUp() {
        data = new CandidateTestData(jdbcTemplate);
        role = data.role("Senior Java Developer", data.seniorityLevel("SENIOR"), true);
        hr = data.user("hr@example.com", "HR");
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    @Test
    void rejectsAnEmailTakenAfterTheServiceCheckWithoutRevealingIt() throws Exception {
        data.candidate("Ada Lovelace", "ada@example.com");
        doReturn(false).when(repository).existsOtherWithEmail(anyString(), any());

        mockMvc.perform(asHr(post(PATH)).content("""
                        {"fullName": "Another Ada", "email": "ada@example.com"}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A record with the same unique value already exists."))
                .andExpect(content().string(not(containsString("ada@example.com"))));
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void rejectsASecondOpenApplicationAddedAfterTheServiceCheck() throws Exception {
        Long candidate = data.candidate("Ada Lovelace", "ada@example.com");
        doAnswer(invocation -> {
            inSeparateTransaction(() -> data.application(candidate, role, "NEW"));
            return delegate(invocation);
        }).when(repository).saveAndFlush(any());

        mockMvc.perform(asHr(post(PATH + "/" + candidate + "/applications")).content("""
                        {"engineeringRoleId": %d, "version": 0}
                        """.formatted(role)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A record with the same unique value already exists."));
        assertThat(jdbcTemplate.queryForObject("select count(*) from candidate_application", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void rejectsAStatusChangeWhenAnotherChangeToTheCandidateCommitsFirst() throws Exception {
        Long candidate = data.candidate("Ada Lovelace", "ada@example.com");
        Long application = data.application(candidate, role, "NEW");
        doAnswer(invocation -> {
            inSeparateTransaction(() -> jdbcTemplate.update(
                    "update candidate set version = version + 1 where id = ?", candidate));
            return delegate(invocation);
        }).when(repository).saveAndFlush(any());

        mockMvc.perform(asHr(patch(PATH + "/" + candidate + "/applications/" + application + "/status")).content("""
                        {"status": "IN_PROCESS", "version": 0}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value(ConflictException.STALE_VERSION_TYPE.toString()));
        assertThat(jdbcTemplate.queryForObject(
                "select status from candidate_application where id = ?", String.class, application)).isEqualTo("NEW");
    }

    /** The spy delegates to the repository proxy through its default answer. */
    private Object delegate(org.mockito.invocation.InvocationOnMock invocation) throws Throwable {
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
