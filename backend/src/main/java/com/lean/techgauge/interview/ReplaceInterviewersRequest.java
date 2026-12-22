package com.lean.techgauge.interview;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * The complete list of interviewers of a draft or scheduled interview. Newly assigned users must be active users with
 * the INTERVIEWER role; users who stay assigned are kept even if they no longer are. A scheduled interview keeps at
 * least one interviewer.
 */
record ReplaceInterviewersRequest(
        @NotNull
        @Size(max = InterviewRules.MAX_INTERVIEWERS)
        List<@NotNull Long> interviewerIds,

        @NotNull
        Long version) {
}
