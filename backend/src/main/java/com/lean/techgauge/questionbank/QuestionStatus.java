package com.lean.techgauge.questionbank;

import java.util.Map;
import java.util.Set;

/**
 * The question lifecycle. Questions are never deleted and never return to DRAFT; archived questions are read-only
 * until they are reactivated.
 */
public enum QuestionStatus {
    DRAFT,
    ACTIVE,
    ARCHIVED;

    private static final Map<QuestionStatus, Set<QuestionStatus>> TRANSITIONS = Map.of(
            DRAFT, Set.of(ACTIVE, ARCHIVED),
            ACTIVE, Set.of(ARCHIVED),
            ARCHIVED, Set.of(ACTIVE));

    boolean canChangeTo(QuestionStatus target) {
        return TRANSITIONS.get(this).contains(target);
    }
}
