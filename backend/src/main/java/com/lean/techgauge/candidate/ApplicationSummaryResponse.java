package com.lean.techgauge.candidate;

import com.lean.techgauge.engineeringrole.EngineeringRoleReference;

/** An application in the candidate list. {@code engineeringRole.active} is false for a deactivated role. */
record ApplicationSummaryResponse(Long id, EngineeringRoleReference engineeringRole, ApplicationStatus status) {
}
