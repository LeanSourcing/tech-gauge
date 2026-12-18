package com.lean.techgauge.questionbank;

import com.lean.techgauge.competency.CompetencyReference;
import com.lean.techgauge.seniority.SeniorityLevelReference;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A question in a list, without its content. Seniority levels are in display order and tags in alphabetical order.
 * {@code active = false} on a reference shows that it was deactivated after it was selected.
 */
record QuestionSummaryResponse(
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
        Instant updatedAt) {
}
