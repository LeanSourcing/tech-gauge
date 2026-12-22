package com.lean.techgauge.interview;

import com.lean.techgauge.candidate.CandidateReference;
import com.lean.techgauge.engineeringrole.EngineeringRoleReference;
import java.time.Instant;
import java.util.List;

/**
 * An interview in an interviewer's list: the candidate's name only, no competencies or questions. Interviewers by
 * last name.
 */
record AssignedInterviewResponse(
        Long id,
        CandidateReference candidate,
        EngineeringRoleReference engineeringRole,
        String templateName,
        Instant scheduledAt,
        int durationMinutes,
        InterviewStatus status,
        List<InterviewerNameResponse> interviewers) {
}
