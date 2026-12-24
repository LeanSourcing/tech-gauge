package com.lean.techgauge.interview;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * The complete list of hiring managers of an interview, who read its report (RPT P4). In any status but cancelled.
 * Newly assigned users must be active users with the HIRING_MANAGER role; users who stay assigned are kept even if
 * they no longer are. The list may be empty.
 */
record ReplaceHiringManagersRequest(
        @NotNull
        @Size(max = InterviewRules.MAX_HIRING_MANAGERS)
        List<@NotNull Long> hiringManagerIds,

        @NotNull
        Long version) {
}
