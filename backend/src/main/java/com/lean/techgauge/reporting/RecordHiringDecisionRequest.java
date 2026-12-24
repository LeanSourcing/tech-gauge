package com.lean.techgauge.reporting;

import com.lean.techgauge.common.TextRules;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * The final hiring decision with its reason (RPT H1); the reason is required and stored trimmed.
 * {@link #toString()} leaves the reason out, so that it never reaches a log.
 */
record RecordHiringDecisionRequest(
        @NotNull
        HiringDecisionChoice decision,

        @NotNull
        @Size(max = REASON_MAX_LENGTH)
        @Pattern(regexp = TextRules.REQUIRED_MULTI_LINE, message = TextRules.REQUIRED_MULTI_LINE_MESSAGE)
        String reason) {

    static final int REASON_MAX_LENGTH = 4000;

    @Override
    public String toString() {
        return "RecordHiringDecisionRequest[decision=%s, reason omitted]".formatted(decision);
    }
}
