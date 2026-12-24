package com.lean.techgauge.interview;

import com.lean.techgauge.candidate.CandidateReference;
import com.lean.techgauge.engineeringrole.EngineeringRoleReference;
import java.time.Instant;
import java.util.List;

/**
 * An interview with its copy of the template, without the questions' content.
 *
 * @param templateName the template's name when the interview was created
 * @param templateVersion the template's version when the interview was created
 */
record InterviewResponse(
        Long id,
        CandidateReference candidate,
        Long candidateApplicationId,
        EngineeringRoleReference engineeringRole,
        Long templateId,
        String templateName,
        long templateVersion,
        Instant scheduledAt,
        int durationMinutes,
        InterviewStatus status,
        List<InterviewerResponse> interviewers,
        List<HiringManagerResponse> hiringManagers,
        List<InterviewCompetencyResponse> competencies,
        List<InterviewQuestionResponse> questions,
        long version,
        Instant createdAt,
        Instant updatedAt) {
}
