package com.lean.techgauge.interview;

import java.util.List;

/**
 * An interview as its assigned interviewer's evaluation sees it.
 *
 * @param started whether the interview is in progress or completed
 * @param competencyIds the interview's copied competencies, in their order
 * @param questionIds the interview's copied questions, in their order
 */
public record AssignedInterviewReference(Long id, boolean started, List<Long> competencyIds,
        List<Long> questionIds) {

    public AssignedInterviewReference {
        competencyIds = List.copyOf(competencyIds);
        questionIds = List.copyOf(questionIds);
    }

    static AssignedInterviewReference from(Interview interview, List<Long> questionIds) {
        return new AssignedInterviewReference(interview.getId(),
                interview.getStatus() == InterviewStatus.IN_PROGRESS
                        || interview.getStatus() == InterviewStatus.COMPLETED,
                interview.getCompetencies().stream().map(InterviewCompetency::getCompetencyId).toList(),
                questionIds);
    }
}
