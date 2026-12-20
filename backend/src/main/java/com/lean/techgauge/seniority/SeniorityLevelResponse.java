package com.lean.techgauge.seniority;


record SeniorityLevelResponse(
        Long id, String code, String name, String description, int displayOrder, boolean active, long version) {

    static SeniorityLevelResponse from(SeniorityLevel level) {
        return new SeniorityLevelResponse(level.getId(), level.getCode(), level.getName(), level.getDescription(),
                level.getDisplayOrder(), level.isActive(), level.getVersion());
    }
}
