package com.lean.techgauge.user;

import com.lean.techgauge.common.EmailRules;

/** Validation rules shared by the user requests. */
final class UserRules {

    /** See {@link EmailRules}. */
    static final String EMAIL = EmailRules.PATTERN;
    static final String EMAIL_MESSAGE = EmailRules.MESSAGE;
    static final int EMAIL_MAX_LENGTH = EmailRules.MAX_LENGTH;

    static final int NAME_MAX_LENGTH = 100;

    static final int PASSWORD_MIN_LENGTH = 12;
    static final int PASSWORD_MAX_LENGTH = 64;
    /** BCrypt uses only the first 72 bytes of a password. */
    static final int PASSWORD_MAX_BYTES = 72;

    /** Consecutive failed logins that lock an account, and for how long. */
    static final int MAX_FAILED_LOGINS = 5;
    static final int LOCK_MINUTES = 15;

    private UserRules() {
    }
}
