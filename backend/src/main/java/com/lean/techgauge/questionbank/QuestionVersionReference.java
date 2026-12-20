package com.lean.techgauge.questionbank;

/** Identifies one content version of a question, for other modules. */
public record QuestionVersionReference(Long id, Long questionId, int versionNumber) {

    static QuestionVersionReference from(QuestionVersion version) {
        return new QuestionVersionReference(version.getId(), version.getQuestionId(), version.getVersionNumber());
    }
}
