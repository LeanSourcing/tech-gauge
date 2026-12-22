package com.lean.techgauge.interview;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/**
 * A new interview starts as a draft, with its own copy of the template's competencies and questions. Without a
 * duration, the template's duration is used. The time and the interviewers are optional until it is scheduled.
 *
 * @param scheduledAt with a time zone offset, for example {@code 2027-01-15T10:00:00+01:00}; in the future
 * @param interviewerIds active users with the INTERVIEWER role, each once
 */
record CreateInterviewRequest(
        @NotNull
        Long candidateApplicationId,

        @NotNull
        Long interviewTemplateId,

        Instant scheduledAt,

        @Min(InterviewRules.MIN_DURATION_MINUTES)
        @Max(InterviewRules.MAX_DURATION_MINUTES)
        Integer durationMinutes,

        @Size(max = InterviewRules.MAX_INTERVIEWERS)
        List<@NotNull Long> interviewerIds) {
}
