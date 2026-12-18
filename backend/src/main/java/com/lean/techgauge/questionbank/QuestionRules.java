package com.lean.techgauge.questionbank;

/** Validation rules shared by the question requests. */
final class QuestionRules {

    /** Words of letters and digits separated by single hyphens. Tags are stored in lowercase. */
    static final String TAG = "[A-Za-z0-9]+(-[A-Za-z0-9]+)*";
    static final String TAG_MESSAGE = "must be words of letters and digits separated by single hyphens";

    private QuestionRules() {
    }
}
