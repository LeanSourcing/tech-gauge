package com.lean.techgauge.competency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mockingDetails;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lean.techgauge.TestcontainersConfiguration;
import com.lean.techgauge.common.TestActors;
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
class CompetencyConcurrencyTests {

    private static final String PATH = "/api/v1/competencies";
    private static final String DUPLICATE_NAME = "A record with the same unique value already exists.";

    @Autowired
    private MockMvc mockMvc;

    @MockitoSpyBean
    private CompetencyRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private TestActors actors;
    private String admin;

    @BeforeEach
    void setUpActor() {
        actors = new TestActors(jdbcTemplate);
        admin = actors.technicalAdministrator();
    }

    @AfterEach
    void cleanUp() {
        repository.deleteAll();
        actors.deleteAll();
    }

    @Test
    void rejectsAnUpdateWhenAnotherUpdateCommitsFirst() throws Exception {
        Long id = existing("Java", true);
        doAnswer(invocation -> {
            inSeparateTransaction(() -> jdbcTemplate.update(
                    "update competency set name = 'Concurrent', version = version + 1 where id = ?", id));
            // The spy delegates to the repository proxy through its default answer
            return mockingDetails(repository).getMockCreationSettings().getDefaultAnswer().answer(invocation);
        }).when(repository).saveAndFlush(any());

        mockMvc.perform(asAdmin(put(PATH + "/" + id)).content("""
                        {"name": "Spring", "category": "BACKEND", "evaluationCriteria": "Criteria", "version": 0}
                        """))
                .andExpect(status().isConflict());
        assertThat(repository.findById(id)).get().returns("Concurrent", Competency::getName);
    }

    @Test
    void rejectsADuplicateActiveNameCreatedAfterTheServiceCheck() throws Exception {
        existing("Java", true);
        doReturn(false).when(repository).existsActiveWithName(anyString());

        mockMvc.perform(asAdmin(post(PATH)).content("""
                        {"name": "JAVA", "category": "BACKEND", "evaluationCriteria": "Criteria"}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(DUPLICATE_NAME));
        assertThat(repository.count()).isOne();
    }

    @Test
    void rejectsARenameThatWouldDuplicateAnActiveNameCreatedAfterTheServiceCheck() throws Exception {
        existing("Java", true);
        Long id = existing("Spring", true);
        doReturn(false).when(repository).existsOtherActiveWithName(anyString(), any());

        mockMvc.perform(asAdmin(put(PATH + "/" + id)).content("""
                        {"name": "JAVA", "category": "BACKEND", "evaluationCriteria": "Criteria", "version": 0}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(DUPLICATE_NAME));
        assertThat(repository.findById(id)).get().returns("Spring", Competency::getName);
    }

    @Test
    void rejectsAReactivationThatWouldDuplicateAnActiveNameCreatedAfterTheServiceCheck() throws Exception {
        Long old = existing("Java", false);
        existing("java", true);
        doReturn(false).when(repository).existsOtherActiveWithName(anyString(), any());

        mockMvc.perform(asAdmin(patch(PATH + "/" + old + "/status")).content("""
                        {"active": true, "version": 0}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(DUPLICATE_NAME));
        assertThat(repository.findById(old)).get().returns(false, Competency::isActive);
    }

    private Long existing(String name, boolean active) {
        Competency competency = new Competency(name, null, CompetencyCategory.BACKEND, "Criteria");
        competency.setActive(active);
        return repository.saveAndFlush(competency).getId();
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
