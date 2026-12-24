package com.lean.techgauge.evaluation;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * One question of the interview with the interviewer's mark (score and note null, {@code notAsked} false when none).
 * The scores give the competencies' scores (D1). {@link #toString()} leaves the note out, so that it never reaches
 * a log.
 */
public record QuestionAssessmentResponse(Long questionId, Integer score, boolean notAsked, String note) {

    /** One entry per question of the interview, in its order, with the evaluation's mark or none. */
    static List<QuestionAssessmentResponse> listOf(Evaluation evaluation, List<Long> questionIds) {
        Map<Long, QuestionAssessment> marks = evaluation.getQuestions().stream()
                .collect(Collectors.toMap(QuestionAssessment::getQuestionId, Function.identity()));
        return questionIds.stream().map(id -> of(id, marks.get(id))).toList();
    }

    private static QuestionAssessmentResponse of(Long questionId, QuestionAssessment assessment) {
        return assessment == null
                ? new QuestionAssessmentResponse(questionId, null, false, null)
                : new QuestionAssessmentResponse(questionId, assessment.getScore(), assessment.isNotAsked(),
                        assessment.getNote());
    }

    /** The same mark without the note. */
    QuestionAssessmentResponse withoutNote() {
        return new QuestionAssessmentResponse(questionId, score, notAsked, null);
    }

    @Override
    public String toString() {
        return "QuestionAssessmentResponse[questionId=%d, score=%d, notAsked=%s, note omitted]"
                .formatted(questionId, score, notAsked);
    }
}
