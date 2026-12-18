package com.lean.techgauge.competency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lean.techgauge.TestcontainersConfiguration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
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
class CompetencyPersistenceTests {

    @Autowired
    private CompetencyRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        repository.deleteAll();
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {
            "NULL, BACKEND, Criteria, null value in column \"name\"",
            "'  ', BACKEND, Criteria, ck_competency_name",
            "Java, NULL,    Criteria, null value in column \"category\"",
            "Java, COOKING, Criteria, ck_competency_category",
            "Java, BACKEND, NULL,     null value in column \"evaluation_criteria\"",
            "Java, BACKEND, '  ',     ck_competency_evaluation_criteria"
    })
    void databaseRejectsInvalidRows(String name, String category, String criteria, String expectedError) {
        assertThatThrownBy(() -> insert(name, category, criteria, true))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(expectedError);
    }

    @Test
    void databaseRejectsTwoActiveCompetenciesWithTheSameNameIgnoringCase() {
        insert("Java and JVM", "BACKEND", "Criteria", true);

        assertThatThrownBy(() -> insert("JAVA AND JVM", "DATA", "Criteria", true))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_competency_active_name");
    }

    @Test
    void databaseComparesNonAsciiNamesIgnoringCase() {
        insert("\u0160ef \u017Divot", "SOFT_SKILLS", "Criteria", true);

        assertThatThrownBy(() -> insert("\u0161EF \u017EIVOT", "SOFT_SKILLS", "Criteria", true))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_competency_active_name");
    }

    @Test
    void databaseAllowsInactiveCompetenciesToShareAName() {
        insert("Java and JVM", "BACKEND", "Criteria", false);
        insert("Java and JVM", "BACKEND", "Criteria", false);

        assertThatCode(() -> insert("java and jvm", "BACKEND", "Criteria", true)).doesNotThrowAnyException();
    }

    @Test
    void storesTheCategoryAsItsName() {
        repository.saveAndFlush(new Competency("Cloud", null, CompetencyCategory.CLOUD_DEVOPS, "Criteria"));

        assertThat(jdbcTemplate.queryForObject("select category from competency", String.class))
                .isEqualTo("CLOUD_DEVOPS");
    }

    @Test
    void onlyOneOfTwoUpdatesLoadedWithTheSameVersionSucceeds() {
        UUID id = repository.saveAndFlush(
                new Competency("Java", null, CompetencyCategory.BACKEND, "Criteria")).getId();
        Competency first = repository.findById(id).orElseThrow();
        Competency second = repository.findById(id).orElseThrow();

        first.update("First", null, CompetencyCategory.BACKEND, "Criteria");
        repository.saveAndFlush(first);
        second.update("Second", null, CompetencyCategory.BACKEND, "Criteria");

        assertThatThrownBy(() -> repository.saveAndFlush(second))
                .isInstanceOf(OptimisticLockingFailureException.class);
        assertThat(repository.findById(id).orElseThrow().getName()).isEqualTo("First");
    }

    private void insert(String name, String category, String criteria, boolean active) {
        jdbcTemplate.update("""
                insert into competency
                    (id, name, category, evaluation_criteria, active, version, created_at, updated_at)
                values (?, ?, ?, ?, ?, 0, now(), now())
                """, UUID.randomUUID(), name, category, criteria, active);
    }
}
