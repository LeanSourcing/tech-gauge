package com.lean.techgauge.questionbank;

import java.time.Instant;
import java.util.UUID;

/** A version in the question's history, without its content. */
record QuestionVersionSummaryResponse(UUID id, int versionNumber, Instant createdAt) {

    static QuestionVersionSummaryResponse from(QuestionVersion version) {
        return new QuestionVersionSummaryResponse(version.getId(), version.getVersionNumber(), version.getCreatedAt());
    }
}
