package com.lean.techgauge.questionbank;

import java.time.Instant;
import java.util.List;

/** The full content of one version, including the expected answer and the rubric. */
record QuestionVersionResponse(
        Long id,
        int versionNumber,
        String questionText,
        String expectedAnswer,
        QuestionRubric rubric,
        String practicalScenario,
        List<String> followUpQuestions,
        Instant createdAt) {

    static QuestionVersionResponse from(QuestionVersion version) {
        QuestionContent content = version.getContent();
        return new QuestionVersionResponse(version.getId(), version.getVersionNumber(), content.questionText(),
                content.expectedAnswer(), QuestionRubric.of(content.rubric()), content.practicalScenario(),
                content.followUpQuestions(), version.getCreatedAt());
    }
}
