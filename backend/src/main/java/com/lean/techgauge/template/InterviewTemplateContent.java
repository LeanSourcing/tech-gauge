package com.lean.techgauge.template;

import java.util.List;

/**
 * What an interview copies from a template. The questions name the exact question version the template uses; their
 * content comes from the question bank.
 *
 * @param competencies in display order
 * @param questions in display order
 */
public record InterviewTemplateContent(
        InterviewTemplateReference template,
        boolean active,
        List<Competency> competencies,
        List<Question> questions) {

    public InterviewTemplateContent {
        competencies = List.copyOf(competencies);
        questions = List.copyOf(questions);
    }

    /** A weighted competency of the template; the minimum score applies to mandatory competencies only. */
    public record Competency(Long competencyId, int weight, boolean mandatory, Integer minimumScore) {
    }

    public record Question(Long questionId, Long questionVersionId, Integer allocatedDurationMinutes) {
    }

    static InterviewTemplateContent from(InterviewTemplate template) {
        return new InterviewTemplateContent(InterviewTemplateReference.from(template),
                template.getStatus() == TemplateStatus.ACTIVE,
                template.getCompetencies().stream()
                        .map(competency -> new Competency(competency.getCompetencyId(), competency.getWeight(),
                                competency.isMandatory(), competency.getMinimumScore()))
                        .toList(),
                template.getQuestions().stream()
                        .map(question -> new Question(question.getQuestionId(), question.getQuestionVersionId(),
                                question.getAllocatedDurationMinutes()))
                        .toList());
    }
}
