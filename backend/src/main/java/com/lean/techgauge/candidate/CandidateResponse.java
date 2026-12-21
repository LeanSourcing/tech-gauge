package com.lean.techgauge.candidate;

import java.time.Instant;
import java.util.List;

/**
 * The candidate details, for HR only, with the internal notes and the applications newest first. {@code version}
 * covers the applications too.
 */
record CandidateResponse(
        Long id,
        String fullName,
        String email,
        String phone,
        String profileReference,
        String internalNotes,
        List<CandidateApplicationResponse> applications,
        long version,
        Instant createdAt,
        Instant updatedAt) {
}
