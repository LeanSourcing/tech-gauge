package com.lean.techgauge.interview;

import java.util.List;
import java.util.Set;

/**
 * An interview as its evaluation results see it: the assigned users and the copied competencies, with the weights
 * and thresholds taken at creation. No question content.
 *
 * @param competencies in the interview's order
 * @param questionIds the IDs of the copied questions, in the interview's order
 */
public record ScoredInterviewReference(Long id, Set<Long> interviewerIds, List<Competency> competencies,
        List<Long> questionIds) {

    public ScoredInterviewReference {
        interviewerIds = Set.copyOf(interviewerIds);
        competencies = List.copyOf(competencies);
        questionIds = List.copyOf(questionIds);
    }

    /** @param minimumScore only for mandatory competencies, and optional for them */
    public record Competency(Long id, String name, int weight, boolean mandatory, Integer minimumScore) {
    }

    static ScoredInterviewReference from(Interview interview, List<Long> questionIds) {
        return new ScoredInterviewReference(interview.getId(), interview.getInterviewerIds(),
                interview.getCompetencies().stream()
                        .map(competency -> new Competency(competency.getCompetencyId(),
                                competency.getCompetencyName(), competency.getWeight(), competency.isMandatory(),
                                competency.getMinimumScore()))
                        .toList(),
                questionIds);
    }
}
