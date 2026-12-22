package com.lean.techgauge.questionbank;

import java.util.List;

/**
 * One question version's content with the question's current metadata. Contains expected answers and rubrics: only
 * for copying into interviews, never for responses to users who may not see them.
 *
 * @param rubric the descriptions for the scores 1 to 5, in that order
 */
public record QuestionVersionContent(
        Long versionId,
        Long questionId,
        int versionNumber,
        String title,
        Long competencyId,
        QuestionType type,
        QuestionDifficulty difficulty,
        int estimatedDurationMinutes,
        String questionText,
        String expectedAnswer,
        List<String> rubric,
        String practicalScenario,
        List<String> followUpQuestions) {

    public QuestionVersionContent {
        rubric = List.copyOf(rubric);
        followUpQuestions = List.copyOf(followUpQuestions);
    }

    static QuestionVersionContent from(Question question, QuestionVersion version) {
        QuestionContent content = version.getContent();
        return new QuestionVersionContent(version.getId(), question.getId(), version.getVersionNumber(),
                question.getTitle(), question.getCompetencyId(), question.getType(), question.getDifficulty(),
                question.getEstimatedDurationMinutes(), content.questionText(), content.expectedAnswer(),
                content.rubric(), content.practicalScenario(), content.followUpQuestions());
    }

    /** No content in logs or error reports. */
    @Override
    public String toString() {
        return "QuestionVersionContent[versionId=%d, questionId=%d]".formatted(versionId, questionId);
    }
}
