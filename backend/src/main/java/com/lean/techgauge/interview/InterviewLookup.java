package com.lean.techgauge.interview;

import java.util.Optional;

/** Read access to interviews for other modules: never the question content. */
public interface InterviewLookup {

    /** Any interview, in any status, for HR's view of its evaluations; empty for an unknown interview. */
    Optional<ScoredInterviewReference> find(Long interviewId);

    /**
     * The interview, if the user is assigned to it and it is scheduled, in progress or completed: the interviews the
     * user sees in the workspace. Empty otherwise.
     */
    Optional<AssignedInterviewReference> findAssigned(Long interviewId, Long userId);

    /**
     * Like {@link #findAssigned}, and keeps the interview from changing (its status or interviewers) until the
     * transaction ends. Needs a read-write transaction.
     */
    Optional<AssignedInterviewReference> lockAssigned(Long interviewId, Long userId);
}
