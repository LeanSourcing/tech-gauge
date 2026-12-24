package com.lean.techgauge.reporting;

import com.lean.techgauge.candidate.CandidateReference;
import java.time.Instant;

/**
 * A completed interview in a hiring manager's list of reports (RPT P5).
 *
 * @param hiringDecision the final decision, or none while it is not recorded (RPT H7)
 */
record ReportSummaryResponse(
        Long interviewId,
        CandidateReference candidate,
        ReportedRoleResponse engineeringRole,
        String templateName,
        Instant scheduledAt,
        int interviewers,
        int submittedEvaluations,
        HiringDecisionChoice hiringDecision) {
}
