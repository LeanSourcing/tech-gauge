package com.lean.techgauge.user;

/** Validation rules shared by the user requests. */
final class UserRules {

    /**
     * Printable ASCII only, one {@code @} and a dot in the domain. Stored in lowercase; limiting it to ASCII keeps
     * Java's and PostgreSQL's lowercase conversions identical.
     */
    static final String EMAIL = "[!-?A-~]+@[!-?A-~]+\\.[!-?A-~]+";
    static final String EMAIL_MESSAGE = "must be an email address of ASCII characters";
    static final int EMAIL_MAX_LENGTH = 254;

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
