package com.lean.techgauge.interview;

import com.lean.techgauge.candidate.CandidateReference;
import com.lean.techgauge.engineeringrole.EngineeringRoleReference;
import java.time.Instant;
import java.util.List;

/** An interview in the list: no competencies or questions. Interviewers by last name. */
record InterviewSummaryResponse(
        Long id,
        CandidateReference candidate,
        Long candidateApplicationId,
        EngineeringRoleReference engineeringRole,
        Long templateId,
        String templateName,
        Instant scheduledAt,
        int durationMinutes,
        InterviewStatus status,
        List<InterviewerResponse> interviewers,
        long version,
        Instant createdAt,
        Instant updatedAt) {
}
