package com.lean.techgauge.template;

import com.lean.techgauge.competency.CompetencyReference;
import com.lean.techgauge.questionbank.QuestionDifficulty;
import com.lean.techgauge.questionbank.QuestionStatus;
import com.lean.techgauge.questionbank.QuestionType;

/**
 * A question of a template, without its content. The metadata and competency are the question's current ones; the
 * version is the one selected for the template. Flags show what changed since the selection:
 * {@code newerVersionAvailable}, a {@code status} other than ACTIVE, and {@code competencyInTemplate} false when the
 * question now belongs to a competency the template does not have. {@code currentQuestionVersionId} is what to send as
 * {@code questionVersionId} to take the newest version.
 */
record TemplateQuestionResponse(
        Long questionId,
        String title,
        CompetencyReference competency,
        boolean competencyInTemplate,
        QuestionType type,
        QuestionDifficulty difficulty,
        int estimatedDurationMinutes,
        QuestionStatus status,
        Long questionVersionId,
        int versionNumber,
        int currentVersionNumber,
        Long currentQuestionVersionId,
        boolean newerVersionAvailable,
        Integer allocatedDurationMinutes) {
}
