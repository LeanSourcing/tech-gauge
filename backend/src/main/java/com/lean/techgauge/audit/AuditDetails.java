package com.lean.techgauge.audit;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Builds the details of an audit entry (AUD A4): IDs, codes and the names of changed fields, never the values of
 * personal data. Lists are sorted, so that equal changes give equal details.
 */
public final class AuditDetails {

    private final Map<String, Object> values = new LinkedHashMap<>();
    private final List<String> changed = new ArrayList<>();
    private boolean listChanged;
    private boolean listCompared;
    private boolean fieldsCompared;

    private AuditDetails() {
    }

    public static AuditDetails create() {
        return new AuditDetails();
    }

    /** An ID or a code, such as the interview of an evaluation or a decision. */
    public AuditDetails with(String name, Object value) {
        values.put(name, value instanceof Enum<?> code ? code.name() : value);
        return this;
    }

    /** IDs or codes, sorted. */
    public AuditDetails withAll(String name, Collection<?> items) {
        values.put(name, sorted(items));
        return this;
    }

    /** A value before and after, such as a status or the roles; collections are sorted. */
    public AuditDetails fromTo(Object from, Object to) {
        values.put("from", plain(from));
        values.put("to", plain(to));
        return this;
    }

    /** The IDs added and removed between two sets. */
    public AuditDetails addedRemoved(Collection<Long> before, Collection<Long> after) {
        values.put("added", sorted(after.stream().filter(id -> !before.contains(id)).toList()));
        values.put("removed", sorted(before.stream().filter(id -> !after.contains(id)).toList()));
        return this;
    }

    /** Names the field when its value changes; the values themselves are not kept. */
    public AuditDetails compare(String field, Object before, Object after) {
        requireNot(listCompared, "compare");
        fieldsCompared = true;
        if (!Objects.equals(before, after)) {
            changed.add(field);
        }
        return this;
    }

    /**
     * The changes between two lists of settings keyed by ID, in their order (B4): the IDs added and removed, the IDs
     * kept with other settings ({@code changed}), and whether the IDs kept are in another order ({@code reordered}).
     * The settings are compared with {@code equals}; they are not kept. Not combined with {@link #compare}: both use
     * {@code changed}, for IDs here and for field names there.
     */
    public AuditDetails listChanges(Map<Long, ?> before, Map<Long, ?> after) {
        requireNot(fieldsCompared || listCompared, "listChanges");
        listCompared = true;
        List<Long> kept = before.keySet().stream().filter(after::containsKey).toList();
        List<Long> keptAfter = after.keySet().stream().filter(before::containsKey).toList();
        List<Long> settingsChanged = kept.stream()
                .filter(id -> !Objects.equals(before.get(id), after.get(id)))
                .toList();
        addedRemoved(before.keySet(), after.keySet());
        values.put("changed", sorted(settingsChanged));
        values.put("reordered", !kept.equals(keptAfter));
        listChanged = !before.keySet().equals(after.keySet()) || !settingsChanged.isEmpty() || !kept.equals(keptAfter);
        return this;
    }

    /** Whether {@link #compare} or {@link #listChanges} found a change. */
    public boolean hasChanges() {
        return !changed.isEmpty() || listChanged;
    }

    Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>(values);
        if (!changed.isEmpty()) {
            map.put("changed", List.copyOf(changed));
        }
        return map;
    }

    private static void requireNot(boolean used, String method) {
        if (used) {
            throw new IllegalStateException("The details already compare a list or fields; " + method
                    + " would overwrite their \"changed\".");
        }
    }

    private static Object plain(Object value) {
        if (value instanceof Collection<?> items) {
            return sorted(items);
        }
        return value instanceof Enum<?> code ? code.name() : value;
    }

    private static List<Object> sorted(Collection<?> items) {
        return items.stream()
                .map(item -> item instanceof Enum<?> code ? (Object) code.name() : item)
                .sorted((left, right) -> left instanceof Number a && right instanceof Number b
                        ? Long.compare(a.longValue(), b.longValue())
                        : String.valueOf(left).compareTo(String.valueOf(right)))
                .toList();
    }
}
