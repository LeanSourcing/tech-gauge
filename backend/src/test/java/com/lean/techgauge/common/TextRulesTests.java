package com.lean.techgauge.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.regex.Pattern;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TextRulesTests {

    private static final Pattern SINGLE_LINE = Pattern.compile(TextRules.SINGLE_LINE);
    private static final Pattern MULTI_LINE = Pattern.compile(TextRules.MULTI_LINE);
    private static final Pattern REQUIRED_MULTI_LINE = Pattern.compile(TextRules.REQUIRED_MULTI_LINE);

    @ParameterizedTest
    @ValueSource(strings = {"Senior", " Senior ", "Senior\u2003II", "\u0160ef \u2713",
            "Senior \uD83D\uDE80"})
    void acceptsSingleLineTextWithVisibleCharacters(String value) {
        assertThat(SINGLE_LINE.matcher(value).matches()).isTrue();
        assertThat(value.strip()).isNotEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\u2003", "\u00a0\u3000", "a\tb", "a\nb", "a\u0000", "\u001f", "a\u0085",
            "\u200b", "\ufeff Senior", "a\u202eb", "Senior \uD800", "\uDC00"})
    void rejectsSingleLineTextThatIsBlankOrContainsControlCharacters(String value) {
        assertThat(SINGLE_LINE.matcher(value).matches()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "Line 1\r\n\tLine 2", "\u0160ef \u2713", "Senior \uD83D\uDE80"})
    void acceptsMultiLineTextWithTabsAndLineBreaks(String value) {
        assertThat(MULTI_LINE.matcher(value).matches()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"a\u0000b", "a\u0007b", "a\u007fb", "a\u000bb", "a\u0085b", "a\u009fb",
            "a\uD800b", "a\uDC00"})
    void rejectsOtherControlCharactersInMultiLineText(String value) {
        assertThat(MULTI_LINE.matcher(value).matches()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Criteria", "\n Line 1\r\n\tLine 2 ", "\u200bCriteria", "\u0160ef \uD83D\uDE80"})
    void acceptsRequiredMultiLineTextWithVisibleCharacters(String value) {
        assertThat(REQUIRED_MULTI_LINE.matcher(value).matches()).isTrue();
        assertThat(value.strip()).isNotEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " \n\t ", "\u2003", "\u200b\ufeff", "a\u0000b", "a\u0085b", "a\uD800"})
    void rejectsRequiredMultiLineTextThatIsBlankOrContainsInvalidCharacters(String value) {
        assertThat(REQUIRED_MULTI_LINE.matcher(value).matches()).isFalse();
    }
}
