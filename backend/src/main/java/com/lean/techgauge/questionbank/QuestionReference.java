package com.lean.techgauge.questionbank;

/** The public view of a question for other modules: its metadata and current version, never its content. */
public record QuestionReference(
        Long id,
        String title,
        Long competencyId,
        QuestionType type,
        QuestionDifficulty difficulty,
        int estimatedDurationMinutes,
        QuestionStatus status,
        Long currentVersionId,
        int currentVersionNumber) {

    static QuestionReference from(Question question, QuestionVersion currentVersion) {
        return new QuestionReference(question.getId(), question.getTitle(), question.getCompetencyId(),
                question.getType(), question.getDifficulty(), question.getEstimatedDurationMinutes(),
                question.getStatus(), currentVersion.getId(), question.getCurrentVersionNumber());
    }
}
