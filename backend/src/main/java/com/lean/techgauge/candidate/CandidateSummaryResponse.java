package com.lean.techgauge.candidate;

import java.time.Instant;
import java.util.List;

/** A candidate in the list: no phone, profile reference or internal notes. Applications newest first. */
record CandidateSummaryResponse(
        Long id,
        String fullName,
        String email,
        List<ApplicationSummaryResponse> applications,
        long version,
        Instant createdAt,
        Instant updatedAt) {
}
