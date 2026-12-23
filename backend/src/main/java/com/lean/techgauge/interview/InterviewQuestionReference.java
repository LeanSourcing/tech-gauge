package com.lean.techgauge.interview;

/**
 * One copied question of an interview as an evaluation needs it, without its content: the question and the
 * competency it was copied with.
 */
public record InterviewQuestionReference(Long questionId, Long competencyId) {
}
