package com.lean.techgauge.template;

import java.util.Map;
import java.util.Set;

/**
 * The template lifecycle, as for questions. Templates are never deleted and never return to DRAFT; archived templates
 * are read-only until they are reactivated.
 */
enum TemplateStatus {
    DRAFT,
    ACTIVE,
    ARCHIVED;

    private static final Map<TemplateStatus, Set<TemplateStatus>> TRANSITIONS = Map.of(
            DRAFT, Set.of(ACTIVE, ARCHIVED),
            ACTIVE, Set.of(ARCHIVED),
            ARCHIVED, Set.of(ACTIVE));

    boolean canChangeTo(TemplateStatus target) {
        return TRANSITIONS.get(this).contains(target);
    }
}
