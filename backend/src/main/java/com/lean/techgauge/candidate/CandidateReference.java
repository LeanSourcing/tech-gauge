package com.lean.techgauge.candidate;

/** A candidate as other modules see it: the name only. */
public record CandidateReference(Long id, String fullName) {
}
