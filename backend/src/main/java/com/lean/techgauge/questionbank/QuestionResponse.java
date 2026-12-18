package com.lean.techgauge.questionbank;

import com.lean.techgauge.competency.CompetencyReference;
import com.lean.techgauge.seniority.SeniorityLevelReference;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Question details: the fields of {@link QuestionSummaryResponse} and the full current content version. */
record QuestionResponse(
        UUID id,
        String title,
        CompetencyReference competency,
        QuestionType type,
        QuestionDifficulty difficulty,
        int estimatedDurationMinutes,
        List<SeniorityLevelReference> seniorityLevels,
        List<String> tags,
        QuestionStatus status,
        int currentVersionNumber,
        long version,
        Instant createdAt,
        Instant updatedAt,
        QuestionVersionResponse currentVersion) {

    static QuestionResponse of(QuestionSummaryResponse summary, QuestionVersion currentVersion) {
        return new QuestionResponse(summary.id(), summary.title(), summary.competency(), summary.type(),
                summary.difficulty(), summary.estimatedDurationMinutes(), summary.seniorityLevels(), summary.tags(),
                summary.status(), summary.currentVersionNumber(), summary.version(), summary.createdAt(),
                summary.updatedAt(), QuestionVersionResponse.from(currentVersion));
    }
}
