package com.lean.techgauge.questionbank;

import java.util.UUID;

/**
 * Optional list filters, combined with AND. {@code tag} matches one tag exactly, ignoring case; {@code search} matches
 * part of the title.
 */
record QuestionFilter(
        UUID competencyId,
        UUID seniorityLevelId,
        QuestionType type,
        QuestionDifficulty difficulty,
        QuestionStatus status,
        String tag,
        String search) {
}
