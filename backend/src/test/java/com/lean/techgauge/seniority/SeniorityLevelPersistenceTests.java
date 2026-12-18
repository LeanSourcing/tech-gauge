package com.lean.techgauge.seniority;

import static org.assertj.core.api.Assertions.assertThat;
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
class SeniorityLevelPersistenceTests {

    @Autowired
    private SeniorityLevelRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        repository.deleteAll();
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {
            "NULL,   Senior, 1,  null value in column \"code\"",
            "SENIOR, NULL,   1,  null value in column \"name\"",
            "senior, Senior, 1,  ck_seniority_level_code",
            "SENIOR, '  ',   1,  ck_seniority_level_name",
            "SENIOR, Senior, -1, ck_seniority_level_display_order"
    })
    void databaseRejectsInvalidRows(String code, String name, int displayOrder, String expectedError) {
        assertThatThrownBy(() -> insert(code, name, displayOrder))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(expectedError);
    }

    @Test
    void databaseRejectsDuplicateCodes() {
        insert("SENIOR", "Senior", 1);

        assertThatThrownBy(() -> insert("SENIOR", "Another", 2))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_seniority_level_code");
    }

    @Test
    void onlyOneOfTwoUpdatesLoadedWithTheSameVersionSucceeds() {
        UUID id = repository.saveAndFlush(new SeniorityLevel("SENIOR", "Senior", null, 1)).getId();
        SeniorityLevel first = repository.findById(id).orElseThrow();
        SeniorityLevel second = repository.findById(id).orElseThrow();

        first.update("First", null, 1);
        repository.saveAndFlush(first);
        second.update("Second", null, 1);

        assertThatThrownBy(() -> repository.saveAndFlush(second))
                .isInstanceOf(OptimisticLockingFailureException.class);
        assertThat(repository.findById(id).orElseThrow().getName()).isEqualTo("First");
    }

    private void insert(String code, String name, int displayOrder) {
        jdbcTemplate.update("""
                insert into seniority_level
                    (id, code, name, display_order, active, version, created_at, updated_at)
                values (?, ?, ?, ?, true, 0, now(), now())
                """, UUID.randomUUID(), code, name, displayOrder);
    }
}
