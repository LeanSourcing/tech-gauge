package com.lean.techgauge.reporting;

import java.time.Instant;

/** The final hiring decision of an interview, with who made it and when (RPT H7). */
record HiringDecisionResponse(
        HiringDecisionChoice decision,
        String reason,
        DecidedByResponse decidedBy,
        Instant decidedAt) {

    /** The hiring manager who decided, by name; also after a deactivation or a removal from the interview. */
    record DecidedByResponse(Long id, String firstName, String lastName) {
    }
}
