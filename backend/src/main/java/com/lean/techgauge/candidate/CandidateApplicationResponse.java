package com.lean.techgauge.candidate;

import com.lean.techgauge.engineeringrole.EngineeringRoleReference;
import java.time.Instant;
import java.time.LocalDate;

/** An application in the candidate details. {@code engineeringRole.active} is false for a deactivated role. */
record CandidateApplicationResponse(
        Long id,
        EngineeringRoleReference engineeringRole,
        String recruitmentReference,
        LocalDate appliedOn,
        ApplicationStatus status,
        Instant createdAt,
        Instant updatedAt) {
}
