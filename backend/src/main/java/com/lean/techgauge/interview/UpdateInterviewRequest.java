package com.lean.techgauge.interview;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;

/**
 * Reschedules a draft or scheduled interview. A changed time must be in the future; a scheduled interview keeps a
 * time.
 */
record UpdateInterviewRequest(
        Instant scheduledAt,

        @NotNull
        @Min(InterviewRules.MIN_DURATION_MINUTES)
        @Max(InterviewRules.MAX_DURATION_MINUTES)
        Integer durationMinutes,

        @NotNull
        Long version) {
}
