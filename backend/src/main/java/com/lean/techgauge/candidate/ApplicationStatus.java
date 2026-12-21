package com.lean.techgauge.candidate;

import java.util.Map;
import java.util.Set;

/**
 * The status of an application, set by HR. NEW, IN_PROCESS and ON_HOLD are open; HIRED, REJECTED and WITHDRAWN close
 * the application for good, so a new attempt is a new application.
 */
enum ApplicationStatus {
    NEW,
    IN_PROCESS,
    ON_HOLD,
    HIRED,
    REJECTED,
    WITHDRAWN;

    private static final Map<ApplicationStatus, Set<ApplicationStatus>> TRANSITIONS = Map.of(
            NEW, Set.of(IN_PROCESS, ON_HOLD, REJECTED, WITHDRAWN),
            IN_PROCESS, Set.of(ON_HOLD, HIRED, REJECTED, WITHDRAWN),
            ON_HOLD, Set.of(IN_PROCESS, REJECTED, WITHDRAWN),
            HIRED, Set.of(),
            REJECTED, Set.of(),
            WITHDRAWN, Set.of());

    boolean canChangeTo(ApplicationStatus target) {
        return TRANSITIONS.get(this).contains(target);
    }

    boolean isOpen() {
        return !TRANSITIONS.get(this).isEmpty();
    }
}
