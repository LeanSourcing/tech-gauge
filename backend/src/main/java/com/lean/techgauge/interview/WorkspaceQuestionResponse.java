package com.lean.techgauge.interview;

import com.lean.techgauge.questionbank.QuestionDifficulty;
import com.lean.techgauge.questionbank.QuestionType;
import java.util.List;

/**
 * A question as copied into the interview, with its full content, for the assigned interviewers only.
 *
 * @param rubric the five rubric levels, for the scores 1 to 5
 */
record WorkspaceQuestionResponse(
        Long questionId,
        Long questionVersionId,
        int questionVersionNumber,
        Long competencyId,
        String title,
        QuestionType type,
        QuestionDifficulty difficulty,
        int estimatedDurationMinutes,
        Integer allocatedDurationMinutes,
        String questionText,
        String expectedAnswer,
        List<String> rubric,
        String practicalScenario,
        List<String> followUpQuestions) {

    static WorkspaceQuestionResponse from(InterviewQuestion question) {
        return new WorkspaceQuestionResponse(question.getQuestionId(), question.getQuestionVersionId(),
                question.getQuestionVersionNumber(), question.getCompetencyId(), question.getTitle(),
                question.getType(), question.getDifficulty(), question.getEstimatedDurationMinutes(),
                question.getAllocatedDurationMinutes(), question.getQuestionText(), question.getExpectedAnswer(),
                question.getRubric(), question.getPracticalScenario(), question.getFollowUpQuestions());
    }

    /** Leaves the content out, so that expected answers and rubrics never reach a log. */
    @Override
    public String toString() {
        return "WorkspaceQuestionResponse[questionId=" + questionId + ", questionVersionId=" + questionVersionId
                + ", competencyId=" + competencyId + "]";
    }
}
