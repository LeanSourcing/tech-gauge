package com.lean.techgauge.interview;

import java.time.Instant;
import java.util.Set;

/**
 * An interview as its report needs it (RPT P1): the copied template, the time and who interviewed. Who may read
 * the report is asked separately ({@link InterviewLookup#isHiringManager}), so that a page of reports does not load
 * every interview's hiring managers. Only completed interviews have a report (P3); {@code completed} says whether this one is.
 */
public record ReportedInterviewReference(
        Long id,
        Long candidateId,
        Long candidateApplicationId,
        Long engineeringRoleId,
        String templateName,
        long templateVersion,
        Instant scheduledAt,
        int durationMinutes,
        boolean completed,
        Set<Long> interviewerIds) {

    public ReportedInterviewReference {
        interviewerIds = Set.copyOf(interviewerIds);
    }

    static ReportedInterviewReference from(Interview interview) {
        return new ReportedInterviewReference(interview.getId(), interview.getCandidateId(),
                interview.getCandidateApplicationId(), interview.getEngineeringRoleId(), interview.getTemplateName(),
                interview.getTemplateVersion(), interview.getScheduledAt(), interview.getDurationMinutes(),
                interview.getStatus() == InterviewStatus.COMPLETED, interview.getInterviewerIds());
    }
}
