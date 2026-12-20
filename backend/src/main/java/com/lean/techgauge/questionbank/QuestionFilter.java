package com.lean.techgauge.questionbank;


/**
 * Optional list filters, combined with AND. {@code tag} matches one tag exactly, ignoring case; {@code search} matches
 * part of the title.
 */
record QuestionFilter(
        Long competencyId,
        Long seniorityLevelId,
        QuestionType type,
        QuestionDifficulty difficulty,
        QuestionStatus status,
        String tag,
        String search) {
}
