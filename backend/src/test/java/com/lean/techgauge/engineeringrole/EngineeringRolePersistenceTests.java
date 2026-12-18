package com.lean.techgauge.engineeringrole;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lean.techgauge.TestcontainersConfiguration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class EngineeringRolePersistenceTests {

    @Autowired
    private EngineeringRoleRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private RoleTestData data;
    private UUID level;
    private UUID competency;

    @BeforeEach
    void setUp() {
        data = new RoleTestData(jdbcTemplate);
        level = data.seniorityLevel("SENIOR", true);
        competency = data.competency("Java", true);
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    @ParameterizedTest
    @CsvSource({
            "'  ', 60,  ck_engineering_role_name",
            "Role, 14,  ck_engineering_role_default_duration",
            "Role, 481, ck_engineering_role_default_duration"
    })
    void databaseRejectsInvalidRoles(String name, int duration, String expectedError) {
        assertThatThrownBy(() -> insertRole(name, level, duration, false))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(expectedError);
    }

    @Test
    void databaseRequiresAnExistingSeniorityLevel() {
        assertThatThrownBy(() -> insertRole("Role", UUID.randomUUID(), 60, false))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_engineering_role_seniority_level");
    }

    @Test
    void databaseRejectsTwoActiveRolesWithTheSameNameIgnoringCase() {
        insertRole("Software Architect", level, 60, false);
        insertRole("Software Architect", level, 60, true);

        assertThatThrownBy(() -> insertRole("SOFTWARE ARCHITECT", level, 60, true))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_engineering_role_active_name");
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {
            "0,   true,  NULL, NULL, ck_engineering_role_competency_weight",
            "101, true,  NULL, NULL, ck_engineering_role_competency_weight",
            "50,  false, 3,    NULL, ck_engineering_role_competency_minimum_score",
            "50,  true,  6,    NULL, ck_engineering_role_competency_minimum_score",
            "50,  true,  NULL, 0,    ck_engineering_role_competency_expected_score",
            "50,  true,  4,    3,    ck_engineering_role_competency_expected_score"
    })
    void databaseRejectsInvalidRoleCompetencies(
            int weight, boolean mandatory, Integer minimum, Integer expected, String expectedError) {
        UUID role = insertRole("Role", level, 60, false);

        assertThatThrownBy(() -> insertRoleCompetency(role, competency, weight, mandatory, minimum, expected))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(expectedError);
    }

    @Test
    void databaseAllowsACompetencyOnlyOncePerRoleAndRequiresItToExist() {
        UUID role = insertRole("Role", level, 60, false);
        insertRoleCompetency(role, competency, 50, true, 3, 4);

        assertThatThrownBy(() -> insertRoleCompetency(role, competency, 20, false, null, null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("pk_engineering_role_competency");
        assertThatThrownBy(() -> insertRoleCompetency(role, UUID.randomUUID(), 20, false, null, null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_engineering_role_competency_competency");
    }

    @Test
    void replacingTheCompetencySetIncrementsTheRoleVersion() {
        EngineeringRole role = repository.saveAndFlush(new EngineeringRole("Role", null, level, 60));
        long created = role.getVersion();

        role.replaceCompetencies(List.of(new RoleCompetency(competency, 50, true, 3, 4, 0)));
        role = repository.saveAndFlush(role);
        role.replaceCompetencies(List.of(new RoleCompetency(competency, 60, true, 3, 4, 0)));
        role = repository.saveAndFlush(role);

        assertThat(role.getVersion()).isEqualTo(created + 2);
        assertThat(jdbcTemplate.queryForObject(
                "select weight from engineering_role_competency where engineering_role_id = ?", Integer.class,
                role.getId())).isEqualTo(60);
    }

    @Test
    void onlyOneOfTwoReplacementsLoadedWithTheSameVersionSucceeds() {
        UUID id = repository.saveAndFlush(new EngineeringRole("Role", null, level, 60)).getId();
        EngineeringRole first = repository.findById(id).orElseThrow();
        EngineeringRole second = repository.findById(id).orElseThrow();

        first.replaceCompetencies(List.of(new RoleCompetency(competency, 40, false, null, null, 0)));
        repository.saveAndFlush(first);
        second.replaceCompetencies(List.of(new RoleCompetency(competency, 70, false, null, null, 0)));

        assertThatThrownBy(() -> repository.saveAndFlush(second))
                .isInstanceOf(OptimisticLockingFailureException.class);
        assertThat(jdbcTemplate.queryForObject(
                "select weight from engineering_role_competency where engineering_role_id = ?", Integer.class, id))
                .isEqualTo(40);
    }

    private UUID insertRole(String name, UUID seniorityLevel, int duration, boolean active) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                insert into engineering_role
                    (id, name, seniority_level_id, default_duration_minutes, active, version, created_at, updated_at)
                values (?, ?, ?, ?, ?, 0, now(), now())
                """, id, name, seniorityLevel, duration, active);
        return id;
    }

    private void insertRoleCompetency(
            UUID role, UUID competencyId, int weight, boolean mandatory, Integer minimum, Integer expected) {
        jdbcTemplate.update("""
                insert into engineering_role_competency
                    (engineering_role_id, competency_id, weight, mandatory, minimum_score, expected_score,
                     display_order)
                values (?, ?, ?, ?, ?, ?, 0)
                """, role, competencyId, weight, mandatory, minimum, expected);
    }
}
