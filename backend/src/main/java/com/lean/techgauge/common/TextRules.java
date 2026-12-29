package com.lean.techgauge.common;

/**
 * Bean Validation patterns for free text. They keep values valid after services trim them and reject
 * characters that cannot be stored correctly: NUL, which PostgreSQL rejects, and unpaired UTF-16 surrogates,
 * which cannot be encoded as UTF-8.
 */
public final class TextRules {

    /** At least one visible character, and no control, invisible formatting or unpaired surrogate characters. */
    public static final String SINGLE_LINE = "(?Us)(?=.*[^\\s\\p{Cf}])[^\\p{Cntrl}\\p{Cf}\\p{Cs}]*";
    public static final String SINGLE_LINE_MESSAGE =
            "must contain visible characters and no control, formatting or invalid characters";

    /** Tabs and line breaks are allowed; other control characters and unpaired surrogates are not. */
    public static final String MULTI_LINE = "[^\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F-\\x9F\\p{Cs}]*";
    public static final String MULTI_LINE_MESSAGE =
            "must not contain invalid characters or control characters other than tabs and line breaks";

    /** Like {@link #MULTI_LINE}, but also requires at least one visible character. */
    public static final String REQUIRED_MULTI_LINE = "(?Us)(?=.*[^\\s\\p{Cf}])" + MULTI_LINE;
    public static final String REQUIRED_MULTI_LINE_MESSAGE = "must contain visible characters and no invalid "
            + "characters or control characters other than tabs and line breaks";

    private TextRules() {
    }

    /** Whether the value contains a control character or an unpaired surrogate, never valid in a search term. */
    public static boolean containsInvalidSearchCharacter(String value) {
        return value.codePoints().anyMatch(
                codePoint -> Character.isISOControl(codePoint) || Character.getType(codePoint) == Character.SURROGATE);
    }
}
