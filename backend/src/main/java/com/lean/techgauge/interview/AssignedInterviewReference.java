package com.lean.techgauge.interview;

import java.util.List;

/**
 * An interview as its assigned interviewer's evaluation sees it.
 *
 * @param started whether the interview is in progress or completed
 * @param competencyIds the interview's copied competencies, in their order
 * @param questions the interview's copied questions with their competencies, in their order
 */
public record AssignedInterviewReference(Long id, boolean started, List<Long> competencyIds,
        List<InterviewQuestionReference> questions) {

    public AssignedInterviewReference {
        competencyIds = List.copyOf(competencyIds);
        questions = List.copyOf(questions);
    }

    /** The IDs of the interview's questions, in their order. */
    public List<Long> questionIds() {
        return questions.stream().map(InterviewQuestionReference::questionId).toList();
    }

    static AssignedInterviewReference from(Interview interview, List<InterviewQuestionReference> questions) {
        return new AssignedInterviewReference(interview.getId(),
                interview.getStatus() == InterviewStatus.IN_PROGRESS
                        || interview.getStatus() == InterviewStatus.COMPLETED,
                interview.getCompetencies().stream().map(InterviewCompetency::getCompetencyId).toList(),
                questions);
    }
}
