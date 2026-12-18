package com.lean.techgauge.questionbank;

/** The fixed difficulty scale, from easiest to hardest. Adding a value also requires a migration of the database check. */
enum QuestionDifficulty {
    BASIC,
    INTERMEDIATE,
    ADVANCED,
    EXPERT
}
