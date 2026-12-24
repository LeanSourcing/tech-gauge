package com.lean.techgauge.interview;

/** A question of an interview by its title, without its content (rubric, expected answer), for the report. */
public record InterviewQuestionTitle(Long questionId, String title) {
}
