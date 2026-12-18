package com.lean.techgauge.questionbank;

import java.util.List;

/**
 * Normalized question content.
 *
 * @param rubric the descriptions for the scores 1 to 5, in that order
 */
record QuestionContent(
        String questionText,
        String expectedAnswer,
        List<String> rubric,
        String practicalScenario,
        List<String> followUpQuestions) {

    static final int RUBRIC_LEVELS = 5;

    QuestionContent {
        if (rubric.size() != RUBRIC_LEVELS) {
            throw new IllegalArgumentException("The rubric needs one description per score from 1 to 5");
        }
        rubric = List.copyOf(rubric);
        followUpQuestions = List.copyOf(followUpQuestions);
    }
}
