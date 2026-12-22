package com.lean.techgauge.interview;

import com.lean.techgauge.questionbank.QuestionDifficulty;
import com.lean.techgauge.questionbank.QuestionType;

/**
 * A question as copied into the interview, without its content: HR does not see question texts, expected answers
 * or rubrics.
 */
record InterviewQuestionResponse(
        Long questionId,
        Long questionVersionId,
        int questionVersionNumber,
        Long competencyId,
        String title,
        QuestionType type,
        QuestionDifficulty difficulty,
        int estimatedDurationMinutes,
        Integer allocatedDurationMinutes) {
}
