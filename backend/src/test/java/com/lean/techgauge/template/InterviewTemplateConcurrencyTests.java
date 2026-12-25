package com.lean.techgauge.template;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mockingDetails;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lean.techgauge.TestcontainersConfiguration;
import com.lean.techgauge.common.TestActors;
import java.util.List;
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
class InterviewTemplateConcurrencyTests {

    private static final String PATH = "/api/v1/interview-templates";

    @Autowired
    private MockMvc mockMvc;

    @MockitoSpyBean
    private InterviewTemplateRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private TemplateTestData data;
    private Long role;
    private Long competency;
    private Long question;

    @BeforeEach
    void setUp() {
        actors = new TestActors(jdbcTemplate);
        admin = actors.technicalAdministrator();
        data = new TemplateTestData(jdbcTemplate);
        role = data.role("Senior Java Developer", data.seniorityLevel("SENIOR"), true);
        competency = data.competency("Java", true);
        question = data.question("Garbage collection", competency, "ACTIVE");
    }

    private TestActors actors;
    private String admin;

    @AfterEach
    void cleanUp() {
        data.deleteAll();
        actors.deleteAll();
    }

    @Test
    void rejectsAReplacementWhenAnotherChangeToTheTemplateCommitsFirst() throws Exception {
        Long id = repository.saveAndFlush(template("Screening", TemplateStatus.DRAFT, false)).getId();
        doAnswer(invocation -> {
            inSeparateTransaction(() -> jdbcTemplate.update(
                    "update interview_template set version = version + 1 where id = ?", id));
            // The spy delegates to the repository proxy through its default answer
            return mockingDetails(repository).getMockCreationSettings().getDefaultAnswer().answer(invocation);
        }).when(repository).saveAndFlush(any());

        mockMvc.perform(asAdmin(put(PATH + "/" + id + "/questions")).content("""
                        {"version": 0, "questions": [{"questionId": %d}]}
                        """.formatted(question)))
                .andExpect(status().isConflict());
        assertThat(jdbcTemplate.queryForObject("select count(*) from interview_template_question", Integer.class))
                .isZero();
    }

    @Test
    void rejectsAReactivationThatWouldDuplicateANameTakenAfterTheServiceCheck() throws Exception {
        Long id = repository.saveAndFlush(template("Screening", TemplateStatus.ARCHIVED, true)).getId();
        repository.saveAndFlush(template("screening", TemplateStatus.DRAFT, false));
        doReturn(false).when(repository).existsOtherCurrentWithName(anyString(), any());

        mockMvc.perform(asAdmin(patch(PATH + "/" + id + "/status")).content("""
                        {"status": "ACTIVE", "version": 0}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A record with the same unique value already exists."));
        assertThat(repository.findById(id)).get().returns(TemplateStatus.ARCHIVED, InterviewTemplate::getStatus);
    }

    /** A template whose single competency is weighted 100, with one question when {@code complete}. */
    private InterviewTemplate template(String name, TemplateStatus status, boolean complete) {
        InterviewTemplate template = new InterviewTemplate(name, null, role, 60);
        template.setStatus(status);
        template.replaceCompetencies(List.of(new TemplateCompetency(competency, 100, false, null, 0)));
        if (complete) {
            template.replaceQuestions(List.of(new TemplateQuestion(question, data.versionId(question, 1), null, 0)));
        }
        return template;
    }

    private void inSeparateTransaction(Runnable action) {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transaction.executeWithoutResult(status -> action.run());
    }

    private MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
        return request.contentType(MediaType.APPLICATION_JSON)
                .with(csrf())
                .with(user(admin).roles("TECHNICAL_ADMIN"));
    }
}
