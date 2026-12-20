package com.lean.techgauge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The development data (changeset 007, context "seed", turned on by the local profile). This context has its own
 * database container, so the data never reaches the other tests. The changeset is also rolled back and applied again.
 */
@SpringBootTest(properties = {"spring.liquibase.contexts=main,seed", "spring.liquibase.test-rollback-on-update=true"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class DevelopmentSeedTests {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void seedsActiveSeniorityLevelsCompetenciesAndRoles() {
        assertThat(jdbcTemplate.queryForList("select code from seniority_level where active order by display_order",
                String.class)).containsExactly("JUNIOR", "MEDIOR", "SENIOR", "LEAD", "PRINCIPAL");
        assertThat(jdbcTemplate.queryForList("select name from competency where active order by name", String.class))
                .containsExactly("Cloud and DevOps", "Concurrency", "Database Design", "Distributed Systems",
                        "Java and JVM", "Leadership", "Security", "Spring Framework", "System Design");
        assertThat(jdbcTemplate.queryForList("select name from engineering_role where active order by name",
                String.class)).containsExactly("Senior Full-Stack Developer", "Senior Software Developer",
                        "Software Architect", "Technical Lead");
    }

    @Test
    void everyActiveRoleMeetsTheRulesOfTheService() {
        // An active role's weights total 100 (EngineeringRoleService.REQUIRED_TOTAL_WEIGHT)
        List<Integer> totals = jdbcTemplate.queryForList("""
                select sum(rc.weight) from engineering_role r
                join engineering_role_competency rc on rc.engineering_role_id = r.id
                where r.active group by r.id
                """, Integer.class);
        assertThat(totals).hasSize(4).containsOnly(100);
        // Each role has at least one mandatory competency with a minimum score, and uses only active data
        assertThat(jdbcTemplate.queryForObject("""
                select count(distinct engineering_role_id) from engineering_role_competency
                where mandatory and minimum_score is not null
                """, Integer.class)).isEqualTo(4);
        assertThat(jdbcTemplate.queryForObject("""
                select count(*) from engineering_role_competency rc
                join competency c on c.id = rc.competency_id
                join engineering_role r on r.id = rc.engineering_role_id
                join seniority_level s on s.id = r.seniority_level_id
                where not (c.active and s.active)
                """, Integer.class)).isZero();
    }

    @Test
    void rolesAreReadableThroughTheApi() throws Exception {
        UUID architect = UUID.fromString("c0000000-0000-4000-8000-000000000003");

        mockMvc.perform(get("/api/v1/engineering-roles/" + architect).with(user("test").roles("TECHNICAL_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Software Architect"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.competencies.length()").value(6))
                .andExpect(jsonPath("$.competencies[0].competency.name").value("System Design"));
    }
}
