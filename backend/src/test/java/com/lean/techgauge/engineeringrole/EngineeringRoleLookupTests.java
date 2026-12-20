package com.lean.techgauge.engineeringrole;

import static org.assertj.core.api.Assertions.assertThat;

import com.lean.techgauge.TestcontainersConfiguration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** The public read access other modules use, such as interview templates. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class EngineeringRoleLookupTests {

    private static final Long UNKNOWN = Long.valueOf(Long.MAX_VALUE - 1);

    @Autowired
    private EngineeringRoleLookup lookup;

    @Autowired
    private EngineeringRoleRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private RoleTestData data;
    private Long senior;
    private Long java;
    private Long spring;

    @BeforeEach
    void setUp() {
        data = new RoleTestData(jdbcTemplate);
        senior = data.seniorityLevel("SENIOR", true);
        java = data.competency("Java", true);
        spring = data.competency("Spring", true);
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    @Test
    void findsRolesByIdAndLeavesOutUnknownOnes() {
        Long developer = role("Senior Java Developer", senior, true);
        Long retired = role("Retired role", senior, false);

        assertThat(lookup.find(developer)).get()
                .isEqualTo(new EngineeringRoleReference(developer, "Senior Java Developer", senior, 90, true));
        assertThat(lookup.find(UNKNOWN)).isEmpty();
        assertThat(lookup.findAll(List.of(developer, retired, developer, UNKNOWN)))
                .containsOnlyKeys(developer, retired)
                .hasEntrySatisfying(retired, role -> assertThat(role.active()).isFalse());
        assertThat(lookup.findAll(List.of())).isEmpty();
    }

    @Test
    void findsTheRolesOfASeniorityLevelActiveOrNot() {
        Long lead = data.seniorityLevel("LEAD", true);
        Long developer = role("Senior Java Developer", senior, true);
        Long retired = role("Retired role", senior, false);
        role("Technical Lead", lead, true);

        assertThat(lookup.findIdsBySeniorityLevel(senior)).containsExactlyInAnyOrder(developer, retired);
        assertThat(lookup.findIdsBySeniorityLevel(UNKNOWN)).isEmpty();
    }

    @Test
    void findsTheCompetenciesOfARoleInDisplayOrder() {
        EngineeringRole role = new EngineeringRole("Senior Java Developer", null, senior, 90);
        role.replaceCompetencies(List.of(
                new RoleCompetency(spring, 40, false, null, 3, 0),
                new RoleCompetency(java, 60, true, 3, 4, 1)));
        Long id = repository.saveAndFlush(role).getId();

        assertThat(lookup.findCompetencies(id)).containsExactly(
                new RoleCompetencyReference(spring, 40, false, null),
                new RoleCompetencyReference(java, 60, true, 3));
        assertThat(lookup.findCompetencies(UNKNOWN)).isEmpty();
    }

    private Long role(String name, Long level, boolean active) {
        EngineeringRole role = new EngineeringRole(name, null, level, 90);
        role.setActive(active);
        return repository.saveAndFlush(role).getId();
    }
}
