package com.lean.techgauge.seniority;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mockingDetails;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
class SeniorityLevelConcurrencyTests {

    private static final String PATH = "/api/v1/seniority-levels";

    @Autowired
    private MockMvc mockMvc;

    @MockitoSpyBean
    private SeniorityLevelRepository repository;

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
        Long id = repository.saveAndFlush(new SeniorityLevel("SENIOR", "Senior", null, 3)).getId();
        doAnswer(invocation -> {
            inSeparateTransaction(() -> jdbcTemplate.update(
                    "update seniority_level set name = 'Concurrent', version = version + 1 where id = ?", id));
            // The spy delegates to the repository proxy through its default answer
            return mockingDetails(repository).getMockCreationSettings().getDefaultAnswer().answer(invocation);
        }).when(repository).saveAndFlush(any());

        mockMvc.perform(asAdmin(put(PATH + "/" + id)).content("""
                        {"name": "Senior II", "displayOrder": 4, "version": 0}
                        """))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        assertThat(repository.findById(id)).get().returns("Concurrent", SeniorityLevel::getName);
    }

    @Test
    void rejectsADuplicateCodeCreatedAfterTheServiceCheck() throws Exception {
        repository.saveAndFlush(new SeniorityLevel("SENIOR", "Senior", null, 3));
        doReturn(false).when(repository).existsByCode("SENIOR");

        mockMvc.perform(asAdmin(post(PATH)).content("""
                        {"code": "SENIOR", "name": "Senior", "displayOrder": 3}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A record with the same unique value already exists."));
        assertThat(repository.count()).isOne();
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
