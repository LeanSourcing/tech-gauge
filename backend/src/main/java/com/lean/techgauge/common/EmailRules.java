package com.lean.techgauge.common;

import java.util.Locale;

/** The email rules shared by user accounts and candidates. */
public final class EmailRules {

    /**
     * Printable ASCII only, one {@code @} and a dot in the domain. Stored in lowercase; limiting it to ASCII keeps
     * Java's and PostgreSQL's lowercase conversions identical.
     */
    public static final String PATTERN = "[!-?A-~]+@[!-?A-~]+\\.[!-?A-~]+";
    public static final String MESSAGE = "must be an email address of ASCII characters";
    public static final int MAX_LENGTH = 254;

    private EmailRules() {
    }

    /** The stored form: lowercase, so that uniqueness ignores case. */
    public static String normalize(String email) {
        return email.toLowerCase(Locale.ROOT);
    }
}
