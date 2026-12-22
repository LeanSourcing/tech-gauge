package com.lean.techgauge.interview;

import java.util.List;

/**
 * An interview as its assigned interviewer's evaluation sees it.
 *
 * @param started whether the interview is in progress or completed
 * @param competencyIds the interview's copied competencies, in their order
 */
public record AssignedInterviewReference(Long id, boolean started, List<Long> competencyIds) {

    public AssignedInterviewReference {
        competencyIds = List.copyOf(competencyIds);
    }

    static AssignedInterviewReference from(Interview interview) {
        return new AssignedInterviewReference(interview.getId(),
                interview.getStatus() == InterviewStatus.IN_PROGRESS
                        || interview.getStatus() == InterviewStatus.COMPLETED,
                interview.getCompetencies().stream().map(InterviewCompetency::getCompetencyId).toList());
    }
}
