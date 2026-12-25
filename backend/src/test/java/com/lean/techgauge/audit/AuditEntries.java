package com.lean.techgauge.audit;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Reads the audit log in the tests of every module. */
public final class AuditEntries {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** One entry; the details are parsed, or empty without any. */
    public record Entry(Long actorUserId, String action, String entityType, Long entityId, String requestId,
            Map<String, Object> details, String rawDetails) {
    }

    private final JdbcTemplate jdbcTemplate;

    public AuditEntries(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Every entry, oldest first. */
    public List<Entry> all() {
        return jdbcTemplate.query("""
                select actor_user_id, action, entity_type, entity_id, request_id, details::text as details
                from audit_log order by id
                """, (row, number) -> {
            String raw = row.getString("details");
            return new Entry(row.getObject("actor_user_id", Long.class), row.getString("action"),
                    row.getString("entity_type"), row.getLong("entity_id"), row.getString("request_id"),
                    raw == null ? Map.of() : JSON.readValue(raw, new TypeReference<Map<String, Object>>() {
                    }), raw);
        });
    }

    /** The actions recorded, oldest first. */
    public List<String> actions() {
        return all().stream().map(Entry::action).toList();
    }

    /** The only entry; fails when there is none or more than one. */
    public Entry single() {
        List<Entry> entries = all();
        if (entries.size() != 1) {
            throw new AssertionError("Expected one audit entry, found " + entries);
        }
        return entries.getFirst();
    }

    /** The last entry; fails when there is none. */
    public Entry last() {
        List<Entry> entries = all();
        if (entries.isEmpty()) {
            throw new AssertionError("Expected an audit entry, found none");
        }
        return entries.getLast();
    }

    /** An action that throws checked exceptions, such as a request. */
    @FunctionalInterface
    public interface Action {
        void run() throws Exception;
    }

    /**
     * Runs the action while the database refuses entries of the given audit action, so that a test can show that a
     * change is not saved without its entry (AUD A3). Existing entries of the action are kept ({@code not valid}). The
     * refusal is removed afterwards in any case.
     */
    public static void refuseAction(JdbcTemplate jdbcTemplate, String action, Action test) throws Exception {
        jdbcTemplate.execute("alter table audit_log add constraint ck_test_refused_action check (action <> '"
                + action.replaceAll("[^A-Z_]", "") + "') not valid");
        try {
            test.run();
        } finally {
            jdbcTemplate.execute("alter table audit_log drop constraint ck_test_refused_action");
        }
    }

    public void deleteAll() {
        jdbcTemplate.update("delete from audit_log");
    }
}
