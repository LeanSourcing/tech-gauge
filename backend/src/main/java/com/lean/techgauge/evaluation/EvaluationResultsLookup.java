package com.lean.techgauge.evaluation;

import java.util.Collection;
import java.util.Map;

/**
 * An interview's evaluation results for other modules, such as its report (RPT P6): the same calculation as HR's
 * view, never calculated again elsewhere.
 */
public interface EvaluationResultsLookup {

    /**
     * Every assigned interviewer's progress, the submitted evaluations and the calculated results, as HR's view has
     * them but without the interviewers' question notes: they stay in the evaluation module (RPT P2). Every
     * question's {@code note} is null.
     */
    EvaluationResultsResponse resultsWithoutNotes(Long interviewId);

    /** How many submitted evaluations each interview has, in one query; interviews without any count 0. */
    Map<Long, Integer> submittedCounts(Collection<Long> interviewIds);
}
