package com.lean.techgauge.seniority;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/** Read access to seniority levels for other modules. */
public interface SeniorityLevelLookup {

    Optional<SeniorityLevelReference> find(Long id);

    /** Returns the levels that exist, by ID, in one query. Unknown IDs are left out. */
    Map<Long, SeniorityLevelReference> findAll(Collection<Long> ids);
}
