package com.lean.techgauge.interview;

import com.lean.techgauge.candidate.CandidateReference;
import com.lean.techgauge.engineeringrole.EngineeringRoleReference;
import java.time.Instant;
import java.util.List;

/**
 * An interview as its assigned interviewers see it: the candidate's name only, the copied competencies and the
 * copied questions with their full content, in order.
 *
 * @param templateName the template's name when the interview was created
 * @param templateVersion the template's version when the interview was created
 */
record InterviewWorkspaceResponse(
        Long id,
        CandidateReference candidate,
        EngineeringRoleReference engineeringRole,
        String templateName,
        long templateVersion,
        Instant scheduledAt,
        int durationMinutes,
        InterviewStatus status,
        List<InterviewerNameResponse> interviewers,
        List<InterviewCompetencyResponse> competencies,
        List<WorkspaceQuestionResponse> questions) {
}
