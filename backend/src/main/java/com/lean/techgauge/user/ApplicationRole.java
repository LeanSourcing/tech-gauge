package com.lean.techgauge.user;

/**
 * The application roles that grant access to TechGauge. They are fixed in code because the authorization
 * annotations refer to them. Unrelated to engineering roles, which describe technical positions.
 */
public enum ApplicationRole {
    HR,
    INTERVIEWER,
    TECHNICAL_ADMIN,
    HIRING_MANAGER
}
