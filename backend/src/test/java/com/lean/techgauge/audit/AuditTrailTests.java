package com.lean.techgauge.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lean.techgauge.TestcontainersConfiguration;
import com.lean.techgauge.common.RequestId;
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

/** Migration 022 and the audit trail (AUD A1-A4, A9). */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AuditTrailTests {

    private static final String INSERT =
            "insert into audit_log (occurred_at, actor_user_id, action, entity_type, entity_id, details) "
                    + "values (now(), ?, ?, ?, 1, ?::jsonb)";

    @Autowired
    private AuditTrail audit;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private AuditEntries entries;
    private Long ada;

    @BeforeEach
    void setUp() {
        entries = new AuditEntries(jdbcTemplate);
        ada = jdbcTemplate.queryForObject("""
                insert into app_user (email, first_name, last_name, password_hash, must_change_password,
                    password_changed_at, failed_login_attempts, active, version, created_at, updated_at)
                values ('ada@example.com', 'Ada', 'Lovelace', '{noop}unused', false, now(), 0, true, 0, now(), now())
                returning id
                """, Long.class);
    }

    @AfterEach
    void cleanUp() {
        MDC.remove(RequestId.MDC_KEY);
        entries.deleteAll();
        jdbcTemplate.update("delete from app_user");
    }

    @Test
    void recordsWhoDidWhatToWhichRecordAndWhenWithTheRequest() {
        MDC.put(RequestId.MDC_KEY, "request-1");
        Instant before = Instant.now().minusMillis(1);

        transaction.executeWithoutResult(status -> audit.record(ada, AuditAction.USER_ROLES_CHANGED, 42L,
                AuditDetails.create().fromTo(List.of("HR"), List.of("TECHNICAL_ADMIN", "HR"))));

        AuditEntries.Entry entry = entries.single();
        assertThat(entry.actorUserId()).isEqualTo(ada);
        assertThat(entry.action()).isEqualTo("USER_ROLES_CHANGED");
        assertThat(entry.entityType()).isEqualTo("USER");
        assertThat(entry.entityId()).isEqualTo(42L);
        assertThat(entry.requestId()).isEqualTo("request-1");
        // Sorted, so that equal changes give equal details
        assertThat(entry.details()).isEqualTo(Map.of("from", List.of("HR"), "to", List.of("HR", "TECHNICAL_ADMIN")));
        assertThat(jdbcTemplate.queryForObject("select jsonb_typeof(details) from audit_log", String.class))
                .isEqualTo("object");
        Instant occurredAt = jdbcTemplate.queryForObject("select occurred_at from audit_log", Instant.class);
        assertThat(occurredAt).isBetween(before, Instant.now());
    }

    @Test
    void recordsTheApplicationItselfWithoutAnActorOrRequestAndWithoutDetails() {
        transaction.executeWithoutResult(status -> audit.record(null, AuditAction.FIRST_ADMINISTRATOR_CREATED, ada));

        AuditEntries.Entry entry = entries.single();
        assertThat(entry.actorUserId()).isNull();
        assertThat(entry.requestId()).isNull();
        assertThat(entry.rawDetails()).isNull();
    }

    @Test
    void refusesToRecordOutsideATransaction() {
        assertThatThrownBy(() -> audit.record(ada, AuditAction.USER_ACTIVATED, ada))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertThat(entries.all()).isEmpty();
    }

    @Test
    void keepsNoEntryOfAChangeThatIsRolledBack() {
        transaction.executeWithoutResult(status -> {
            audit.record(ada, AuditAction.USER_ACTIVATED, ada);
            status.setRollbackOnly();
        });

        assertThat(entries.all()).isEmpty();
    }

    @Test
    void offersNoWayToChangeOrDeleteEntries() {
        // Append only (AUD A9): the repository saves and, since Step 50 (N8), reads; nothing else
        assertThat(Arrays.stream(AuditLogRepository.class.getMethods()).map(Method::getName))
                .containsExactlyInAnyOrder("save", "findById", "search");
    }

    @Test
    void refusesAnUnknownActor() {
        assertThatThrownBy(() -> jdbcTemplate.update(INSERT, Long.MAX_VALUE - 1, "USER_ACTIVATED", "USER", null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_audit_log_actor_user");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "'  '           | USER  | '{}'  | ck_audit_log_action",
        "USER_ACTIVATED | ' '   | '{}'  | ck_audit_log_entity_type",
        "USER_ACTIVATED | USER  | '[1]' | ck_audit_log_details",
        "USER_ACTIVATED | USER  | '\"x\"' | ck_audit_log_details",
    })
    void refusesAnInvalidEntry(String action, String entityType, String details, String constraint) {
        assertThatThrownBy(() -> jdbcTemplate.update(INSERT, ada, action, entityType, details))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(constraint);
    }

    @Test
    void hasTheIndexesOfTheLaterSearches() {
        assertThat(jdbcTemplate.queryForList("""
                select indexname || ':' || indexdef from pg_indexes where tablename = 'audit_log' order by indexname
                """, String.class))
                .anySatisfy(index -> assertThat(index).startsWith("ix_audit_log_actor_user:")
                        .endsWith("(actor_user_id, occurred_at)"))
                .anySatisfy(index -> assertThat(index).startsWith("ix_audit_log_entity:")
                        .endsWith("(entity_type, entity_id, occurred_at)"))
                .anySatisfy(index -> assertThat(index).startsWith("ix_audit_log_occurred_at:")
                        .endsWith("(occurred_at)"))
                .anySatisfy(index -> assertThat(index).startsWith("pk_audit_log:"));
    }

    @Test
    void namesTheRecordOfEachActionInColumnsWideEnough() {
        assertThat(AuditAction.HIRING_DECISION_RECORDED.entity()).isEqualTo(AuditEntity.HIRING_DECISION);
        assertThat(AuditAction.APPLICATION_STATUS_CHANGED.entity()).isEqualTo(AuditEntity.CANDIDATE_APPLICATION);
        assertThat(AuditAction.HIRING_MANAGERS_CHANGED.entity()).isEqualTo(AuditEntity.INTERVIEW);
        assertThat(List.of(AuditAction.values())).allSatisfy(action -> assertThat(action.name()).hasSizeLessThan(60));
        assertThat(List.of(AuditEntity.values())).allSatisfy(entity -> assertThat(entity.name()).hasSizeLessThan(40));
    }
}
