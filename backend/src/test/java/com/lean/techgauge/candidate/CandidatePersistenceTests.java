package com.lean.techgauge.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lean.techgauge.TestcontainersConfiguration;
import com.lean.techgauge.common.PageQuery;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** The database rules of migration 011, checked without the service, and the number of queries of the list. */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@Import(TestcontainersConfiguration.class)
class CandidatePersistenceTests {

    @Autowired
    private CandidateRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private CandidateService service;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private CandidateTestData data;
    private Long role;

    @BeforeEach
    void setUp() {
        data = new CandidateTestData(jdbcTemplate);
        role = data.role("Senior Java Developer", data.seniorityLevel("SENIOR"), true);
    }

    @AfterEach
    void cleanUp() {
        data.deleteAll();
    }

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {
            "'  ',  ada@example.com, null, null, null, ck_candidate_full_name",
            "Ada,   Ada@example.com, null, null, null, ck_candidate_email",
            "Ada,   ada.example.com, null, null, null, ck_candidate_email",
            "Ada,   ada@example.com, ' ',  null, null, ck_candidate_phone",
            "Ada,   ada@example.com, null, ' ',  null, ck_candidate_profile_reference",
            "Ada,   ada@example.com, null, null, ' ',  ck_candidate_internal_notes"
    })
    void databaseRejectsInvalidCandidates(String fullName, String email, String phone, String profileReference,
            String internalNotes, String expectedError) {
        assertThatThrownBy(() -> jdbcTemplate.update("""
                insert into candidate (full_name, email, phone, profile_reference, internal_notes, version,
                    created_at, updated_at)
                values (?, ?, ?, ?, ?, 0, now(), now())
                """, fullName, email, phone, profileReference, internalNotes))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(expectedError);
    }

    @Test
    void databaseKeepsEmailsUnique() {
        data.candidate("Ada Lovelace", "ada@example.com");

        assertThatThrownBy(() -> data.candidate("Another Ada", "ada@example.com"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_candidate_email");
        assertThat(repository.count()).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({
            "DONE, ck_candidate_application_status",
            "new,  ck_candidate_application_status"
    })
    void databaseRejectsUnknownApplicationStatuses(String status, String expectedError) {
        Long candidate = data.candidate("Ada Lovelace", "ada@example.com");

        assertThatThrownBy(() -> data.application(candidate, role, status))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(expectedError);
    }

    @Test
    void databaseRejectsABlankRecruitmentReference() {
        Long candidate = data.candidate("Ada Lovelace", "ada@example.com");

        assertThatThrownBy(() -> jdbcTemplate.update("""
                insert into candidate_application (candidate_id, engineering_role_id, recruitment_reference,
                    applied_on, status, created_at, updated_at)
                values (?, ?, ' ', current_date, 'NEW', now(), now())
                """, candidate, role))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_candidate_application_recruitment_reference");
    }

    @Test
    void databaseRequiresAnExistingCandidateAndRole() {
        Long candidate = data.candidate("Ada Lovelace", "ada@example.com");

        assertThatThrownBy(() -> data.application(Long.MAX_VALUE, role, "NEW"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_candidate_application_candidate");
        assertThatThrownBy(() -> data.application(candidate, Long.MAX_VALUE, "NEW"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_candidate_application_engineering_role");
    }

    @Test
    void databaseAllowsOneOpenApplicationPerRoleAndAnyNumberOfClosedOnes() {
        Long candidate = data.candidate("Ada Lovelace", "ada@example.com");
        Long other = data.role("Software Architect", data.seniorityLevel("LEAD"), true);
        data.application(candidate, role, "REJECTED");
        data.application(candidate, role, "WITHDRAWN");
        data.application(candidate, role, "IN_PROCESS");
        data.application(candidate, other, "NEW");

        for (String status : new String[] {"NEW", "IN_PROCESS", "ON_HOLD"}) {
            assertThatThrownBy(() -> data.application(candidate, role, status))
                    .isInstanceOf(DataIntegrityViolationException.class)
                    .hasMessageContaining("uq_candidate_application_open_role");
        }
        data.application(candidate, role, "HIRED");
        assertThat(jdbcTemplate.queryForObject("select count(*) from candidate_application", Integer.class))
                .isEqualTo(5);
    }

    @Test
    void listsAPageWithABoundedNumberOfQueries() {
        Long architect = data.role("Software Architect", data.seniorityLevel("LEAD"), true);
        for (int index = 0; index < 12; index++) {
            Long candidate = data.candidate("Candidate " + index, "candidate" + index + "@example.com");
            data.application(candidate, role, "NEW");
            data.application(candidate, architect, "REJECTED");
        }
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        assertThat(service.list(null, null, null, new PageQuery(0, 100, null, null)).content()).hasSize(12)
                .allSatisfy(candidate -> assertThat(candidate.applications()).hasSize(2));

        // Page, count, the applications of the page, the role lookup
        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(4);
    }

    @Test
    void anApplicationCannotOutliveItsCandidateOrRole() {
        Long candidate = data.candidate("Ada Lovelace", "ada@example.com");
        data.application(candidate, role, "NEW");

        assertThatThrownBy(() -> jdbcTemplate.update("delete from candidate where id = ?", candidate))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("delete from engineering_role where id = ?", role))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
