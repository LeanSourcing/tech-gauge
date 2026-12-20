package com.lean.techgauge.engineeringrole;

/** The public view of an engineering role for other modules, without its competency set. */
public record EngineeringRoleReference(
        Long id, String name, Long seniorityLevelId, int defaultDurationMinutes, boolean active) {

    static EngineeringRoleReference from(EngineeringRole role) {
        return new EngineeringRoleReference(role.getId(), role.getName(), role.getSeniorityLevelId(),
                role.getDefaultDurationMinutes(), role.isActive());
    }
}
