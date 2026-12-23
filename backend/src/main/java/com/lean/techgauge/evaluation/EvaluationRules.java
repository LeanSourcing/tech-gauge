package com.lean.techgauge.evaluation;

/** Limits of evaluations, matching migrations 015 and 017. */
final class EvaluationRules {

    static final int MIN_SCORE = 1;
    static final int MAX_SCORE = 5;
    static final int GENERAL_FEEDBACK_MAX_LENGTH = 4000;
    static final int STRENGTHS_MAX_LENGTH = 2000;
    static final int WEAKNESSES_MAX_LENGTH = 2000;
    static final int EVIDENCE_MAX_LENGTH = 2000;
    static final int NOTE_MAX_LENGTH = 2000;

    /** An interview has at most this many competencies, as a template does. */
    static final int MAX_SCORES = 50;

    /** An interview has at most this many questions, as a template does. */
    static final int MAX_QUESTIONS = 50;

    private EvaluationRules() {
    }
}
