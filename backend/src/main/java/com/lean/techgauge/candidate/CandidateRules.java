package com.lean.techgauge.candidate;

import java.time.LocalDate;

/** Validation rules shared by the candidate requests. */
final class CandidateRules {

    static final int FULL_NAME_MAX_LENGTH = 200;
    static final int PHONE_MAX_LENGTH = 40;
    static final int PROFILE_REFERENCE_MAX_LENGTH = 500;
    static final int INTERNAL_NOTES_MAX_LENGTH = 4000;
    static final int RECRUITMENT_REFERENCE_MAX_LENGTH = 100;

    /** The earliest application date accepted; older dates are typing mistakes. */
    static final LocalDate EARLIEST_APPLIED_ON = LocalDate.of(2000, 1, 1);

    /**
     * Digits with optional spaces, dots, slashes, hyphens, parentheses and a leading plus; at least one digit. Spaces
     * around it are allowed and stripped; line breaks and other whitespace are not.
     */
    static final String PHONE = " *\\+?[0-9 ()./-]*[0-9][0-9 ()./-]*";
    static final String PHONE_MESSAGE = "must be a phone number of digits, spaces and the characters + ( ) . / -";

    private CandidateRules() {
    }
}
