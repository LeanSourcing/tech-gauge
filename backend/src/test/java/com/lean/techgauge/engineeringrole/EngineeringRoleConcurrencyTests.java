package com.lean.techgauge.engineeringrole;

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
class EngineeringRoleConcurrencyTests {

    private static final String PATH = "/api/v1/engineering-roles";

    @Autowired
    private MockMvc mockMvc;

    @MockitoSpyBean
    private EngineeringRoleRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private RoleTestData data;
    private Long level;
    private Long competency;

    @BeforeEach
    void setUp() {
        actors = new TestActors(jdbcTemplate);
        admin = actors.technicalAdministrator();
        data = new RoleTestData(jdbcTemplate);
        level = data.seniorityLevel("SENIOR", true);
        competency = data.competency("Java", true);
    }

    private TestActors actors;
    private String admin;

    @AfterEach
    void cleanUp() {
        data.deleteAll();
        actors.deleteAll();
    }

    @Test
    void rejectsAReplacementWhenAnotherChangeToTheRoleCommitsFirst() throws Exception {
        Long id = repository.saveAndFlush(new EngineeringRole("Senior Java Developer", null, level, 60)).getId();
        doAnswer(invocation -> {
            inSeparateTransaction(() -> jdbcTemplate.update(
                    "update engineering_role set version = version + 1 where id = ?", id));
            // The spy delegates to the repository proxy through its default answer
            return mockingDetails(repository).getMockCreationSettings().getDefaultAnswer().answer(invocation);
        }).when(repository).saveAndFlush(any());

        mockMvc.perform(asAdmin(put(PATH + "/" + id + "/competencies")).content("""
                        {"version": 0, "competencies": [{"competencyId": "%s", "weight": 50, "mandatory": false}]}
                        """.formatted(competency)))
                .andExpect(status().isConflict());
        assertThat(jdbcTemplate.queryForObject("select count(*) from engineering_role_competency", Integer.class))
                .isZero();
    }

    @Test
    void rejectsAReplacementWhenAStatusChangeBasedOnTheSameVersionCommitsFirst() throws Exception {
        Long id = role("Senior Java Developer", false);
        doAnswer(invocation -> {
            // The committed effect of a concurrent PATCH /status with version 1
            inSeparateTransaction(() -> jdbcTemplate.update(
                    "update engineering_role set active = true, version = version + 1 where id = ?", id));
            return mockingDetails(repository).getMockCreationSettings().getDefaultAnswer().answer(invocation);
        }).when(repository).saveAndFlush(any());

        mockMvc.perform(asAdmin(put(PATH + "/" + id + "/competencies")).content("""
                        {"version": 1, "competencies": [{"competencyId": "%s", "weight": 60, "mandatory": false}]}
                        """.formatted(competency)))
                .andExpect(status().isConflict());
        assertThat(jdbcTemplate.queryForObject(
                "select weight from engineering_role_competency where engineering_role_id = ?", Integer.class, id))
                .isEqualTo(100);
    }

    @Test
    void rejectsAnActivationThatWouldDuplicateAnActiveNameCreatedAfterTheServiceCheck() throws Exception {
        role("Senior Java Developer", true);
        Long id = role("senior java developer", false);
        doReturn(false).when(repository).existsOtherActiveWithName(anyString(), any());

        mockMvc.perform(asAdmin(patch(PATH + "/" + id + "/status")).content("""
                        {"active": true, "version": 1}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A record with the same unique value already exists."));
        assertThat(repository.findById(id)).get().returns(false, EngineeringRole::isActive);
    }

    /** Creates a role whose single competency is weighted 100; its version is 1. */
    private Long role(String name, boolean active) {
        EngineeringRole role = repository.saveAndFlush(new EngineeringRole(name, null, level, 60));
        role.replaceCompetencies(List.of(new RoleCompetency(competency, 100, false, null, null, 0)));
        role.setActive(active);
        return repository.saveAndFlush(role).getId();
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
