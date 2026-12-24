package com.lean.techgauge.interview;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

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

    /** Any interview, in any status, for its report; empty for an unknown interview. */
    Optional<ReportedInterviewReference> findReported(Long interviewId);

    /** Whether the user is assigned to the interview as a hiring manager; false for an unknown interview. */
    boolean isHiringManager(Long interviewId, Long userId);

    /**
     * The interview, in any status, if the user is one of its hiring managers; empty otherwise. Keeps the interview
     * from changing, and a second caller from deciding at the same time, until the transaction ends (RPT H4). Needs a
     * read-write transaction.
     */
    Optional<ReportedInterviewReference> lockForHiringManager(Long interviewId, Long userId);

    /** The interview's question titles, in its order. */
    List<InterviewQuestionTitle> findQuestionTitles(Long interviewId);

    /** The completed interviews the user is assigned to as a hiring manager. */
    Page<ReportedInterviewReference> findCompletedForHiringManager(Long userId, Pageable pageable);
}
