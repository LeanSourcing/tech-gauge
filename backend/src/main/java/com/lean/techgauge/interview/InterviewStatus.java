package com.lean.techgauge.interview;

import java.util.Map;
import java.util.Set;

/**
 * The interview lifecycle, set by HR. Only drafts and scheduled interviews can be edited; COMPLETED and CANCELLED
 * are final.
 */
enum InterviewStatus {
    DRAFT,
    SCHEDULED,
    IN_PROGRESS,
    COMPLETED,
    CANCELLED;

    /** Assigned interviewers see an interview once it is scheduled; HR is still arranging drafts. */
    static final Set<InterviewStatus> VISIBLE_TO_INTERVIEWERS = Set.of(SCHEDULED, IN_PROGRESS, COMPLETED);

    private static final Map<InterviewStatus, Set<InterviewStatus>> TRANSITIONS = Map.of(
            DRAFT, Set.of(SCHEDULED, CANCELLED),
            SCHEDULED, Set.of(IN_PROGRESS, CANCELLED),
            IN_PROGRESS, Set.of(COMPLETED, CANCELLED),
            COMPLETED, Set.of(),
            CANCELLED, Set.of());

    boolean canChangeTo(InterviewStatus target) {
        return TRANSITIONS.get(this).contains(target);
    }

    boolean isEditable() {
        return this == DRAFT || this == SCHEDULED;
    }
}
