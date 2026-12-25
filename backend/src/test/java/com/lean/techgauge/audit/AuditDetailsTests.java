package com.lean.techgauge.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The details hold IDs, codes and the names of changed fields, never their values (AUD A4). */
class AuditDetailsTests {

    private enum Status { NEW, IN_PROCESS }

    @Test
    void namesChangedFieldsWithoutTheirValues() {
        AuditDetails details = AuditDetails.create()
                .compare("email", "ada@example.com", "ada.king@example.com")
                .compare("phone", null, null)
                .compare("appliedOn", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1))
                .compare("fullName", "Ada Lovelace", "Ada King");

        assertThat(details.hasChanges()).isTrue();
        assertThat(details.toMap()).isEqualTo(Map.of("changed", List.of("email", "fullName")));
        assertThat(details.toMap().toString()).doesNotContain("ada", "Ada");
    }

    @Test
    void hasNoChangesWhenEveryValueIsTheSame() {
        AuditDetails details = AuditDetails.create().with("candidateId", 7L).compare("phone", "123", "123");

        assertThat(details.hasChanges()).isFalse();
        assertThat(details.toMap()).isEqualTo(Map.of("candidateId", 7L));
    }

    @Test
    void sortsIdsAndCodesAndWritesCodesByName() {
        assertThat(AuditDetails.create().withAll("interviewerIds", List.of(12L, 3L, 7L)).toMap())
                .isEqualTo(Map.of("interviewerIds", List.of(3L, 7L, 12L)));
        assertThat(AuditDetails.create().fromTo(Status.NEW, Status.IN_PROCESS).toMap())
                .isEqualTo(Map.of("from", "NEW", "to", "IN_PROCESS"));
        assertThat(AuditDetails.create().fromTo(Set.of(Status.NEW, Status.IN_PROCESS), Set.of(Status.NEW)).toMap())
                .isEqualTo(Map.of("from", List.of("IN_PROCESS", "NEW"), "to", List.of("NEW")));
        assertThat(AuditDetails.create().with("decision", Status.NEW).toMap()).isEqualTo(Map.of("decision", "NEW"));
    }

    @Test
    void listsTheUsersAddedAndRemoved() {
        assertThat(AuditDetails.create().addedRemoved(Set.of(1L, 2L, 30L), List.of(30L, 4L, 1L)).toMap())
                .isEqualTo(Map.of("added", List.of(4L), "removed", List.of(2L)));
        assertThat(AuditDetails.create().addedRemoved(Set.of(), List.of(10L, 9L)).toMap())
                .isEqualTo(Map.of("added", List.of(9L, 10L), "removed", List.of()));
    }

    private record Settings(int weight, boolean mandatory) { }

    @Test
    void listsTheItemsAddedRemovedAndChangedWithoutTheirSettings() {
        Map<Long, Settings> before = ordered(item(1L, 40, true), item(2L, 30, false),
                item(3L, 30, false));
        Map<Long, Settings> after = ordered(item(1L, 40, true), item(3L, 20, true),
                item(5L, 40, false));

        AuditDetails details = AuditDetails.create().listChanges(before, after);

        assertThat(details.hasChanges()).isTrue();
        assertThat(details.toMap()).isEqualTo(Map.of("added", List.of(5L), "removed", List.of(2L),
                "changed", List.of(3L), "reordered", false));
        assertThat(details.toMap().toString()).doesNotContain("40", "weight");
    }

    @Test
    void notesAnotherOrderOfTheSameItems() {
        Map<Long, Settings> before = ordered(item(1L, 50, true), item(2L, 50, true));
        Map<Long, Settings> after = ordered(item(2L, 50, true), item(1L, 50, true));

        AuditDetails details = AuditDetails.create().listChanges(before, after);

        assertThat(details.hasChanges()).isTrue();
        assertThat(details.toMap()).isEqualTo(Map.of("added", List.of(), "removed", List.of(),
                "changed", List.of(), "reordered", true));
    }

    @Test
    void anItemAddedOrRemovedIsNoReordering() {
        Map<Long, Settings> before = ordered(item(1L, 50, true), item(2L, 50, true));
        Map<Long, Settings> after = ordered(item(9L, 10, true), item(2L, 50, true));

        assertThat(AuditDetails.create().listChanges(before, after).toMap())
                .containsEntry("reordered", false).containsEntry("added", List.of(9L))
                .containsEntry("removed", List.of(1L));
    }

    @Test
    void notesAnotherOrderOfTheItemsKeptBesideThoseAddedAndRemoved() {
        Map<Long, Settings> before = ordered(item(1L, 30, true), item(2L, 30, true), item(3L, 40, true));
        Map<Long, Settings> after = ordered(item(3L, 40, true), item(9L, 30, true), item(1L, 30, true));

        assertThat(AuditDetails.create().listChanges(before, after).toMap()).isEqualTo(Map.of("added", List.of(9L),
                "removed", List.of(2L), "changed", List.of(), "reordered", true));
    }

    @Test
    void refusesToCompareFieldsAndAListInTheSameDetails() {
        Map<Long, Settings> list = ordered(item(1L, 50, true));

        assertThatThrownBy(() -> AuditDetails.create().compare("name", "A", "B").listChanges(list, list))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> AuditDetails.create().listChanges(list, list).compare("name", "A", "B"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> AuditDetails.create().listChanges(list, list).listChanges(list, list))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void hasNoChangesForTheSameList() {
        Map<Long, Settings> list = ordered(item(1L, 50, true), item(2L, 50, false));

        assertThat(AuditDetails.create().listChanges(list, new LinkedHashMap<>(list)).hasChanges()).isFalse();
        assertThat(AuditDetails.create().listChanges(Map.of(), Map.of()).hasChanges()).isFalse();
    }

    private static Map.Entry<Long, Settings> item(Long id, int weight, boolean mandatory) {
        return Map.entry(id, new Settings(weight, mandatory));
    }

    @SafeVarargs
    private static Map<Long, Settings> ordered(Map.Entry<Long, Settings>... entries) {
        Map<Long, Settings> map = new LinkedHashMap<>();
        for (Map.Entry<Long, Settings> entry : entries) {
            map.put(entry.getKey(), entry.getValue());
        }
        return map;
    }
}
