package com.lean.techgauge.competency;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/** Read access to competencies for other modules. */
public interface CompetencyLookup {

    /** Returns the competencies that exist, by ID, in one query. Unknown IDs are left out. */
    Map<UUID, CompetencyReference> findAll(Collection<UUID> ids);
}
