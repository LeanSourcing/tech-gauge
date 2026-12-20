package com.lean.techgauge.seniority;


/** The public view of a seniority level for other modules. */
public record SeniorityLevelReference(Long id, String code, String name, int displayOrder, boolean active) {

    static SeniorityLevelReference from(SeniorityLevel level) {
        return new SeniorityLevelReference(
                level.getId(), level.getCode(), level.getName(), level.getDisplayOrder(), level.isActive());
    }
}
