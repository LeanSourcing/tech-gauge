package com.lean.techgauge.evaluation;

import java.time.Instant;

/** An assigned interviewer and how far they are; {@code submittedAt} only once submitted. */
public record InterviewerProgressResponse(Long id, String firstName, String lastName, EvaluationProgress progress,
        Instant submittedAt) {
}
