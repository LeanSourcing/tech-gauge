package com.lean.techgauge.seniority;

import java.util.UUID;

/** The public view of a seniority level for other modules. */
public record SeniorityLevelReference(UUID id, String code, String name, boolean active) {

    static SeniorityLevelReference from(SeniorityLevel level) {
        return new SeniorityLevelReference(level.getId(), level.getCode(), level.getName(), level.isActive());
    }
}
