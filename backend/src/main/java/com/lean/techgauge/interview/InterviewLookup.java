package com.lean.techgauge.interview;

import java.util.Optional;

/** Read access to interviews for other modules, limited to what an assigned interviewer may see. */
public interface InterviewLookup {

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
