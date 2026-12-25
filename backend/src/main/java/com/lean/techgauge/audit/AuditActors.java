package com.lean.techgauge.audit;

import java.util.Collection;
import java.util.Map;

/**
 * Names the actors of audit entries (AUD N5). Declared here and implemented by the {@code user} module, which already
 * depends on {@code audit} to record its changes, so that the dependency between the two modules goes one way only.
 */
public interface AuditActors {

    /** The users that exist, by ID, in one query. Unknown IDs are left out. */
    Map<Long, AuditActor> findAll(Collection<Long> ids);
}
