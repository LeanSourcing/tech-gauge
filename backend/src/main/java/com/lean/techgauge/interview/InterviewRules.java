package com.lean.techgauge.interview;

/** Validation rules shared by the interview requests. */
final class InterviewRules {

    static final int MIN_DURATION_MINUTES = 15;
    static final int MAX_DURATION_MINUTES = 480;

    /** A scheduled interview has at least one interviewer. */
    static final int MAX_INTERVIEWERS = 5;

    /** Hiring managers read the interview's report (RPT P4). */
    static final int MAX_HIRING_MANAGERS = 5;

    private InterviewRules() {
    }
}
