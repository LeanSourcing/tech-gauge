package com.lean.techgauge.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SearchPatternTests {

    @Test
    void matchesEverythingWithoutASearchTerm() {
        assertThat(SearchPattern.contains(null)).isEqualTo("%");
    }

    @Test
    void escapesWildcards() {
        assertThat(SearchPattern.contains(" 50%_a! ")).isEqualTo("%50!%!_a!!%");
    }

    @ParameterizedTest
    @ValueSource(strings = {"a\u0000b", "a\u0085b", "a\uD800b"})
    void rejectsControlCharactersAndUnpairedSurrogates(String search) {
        assertThatThrownBy(() -> SearchPattern.contains(search))
                .isInstanceOf(InvalidFieldException.class)
                .extracting("field").isEqualTo("search");
    }

    @Test
    void acceptsCharactersOutsideTheBasicPlane() {
        assertThat(SearchPattern.contains("\uD83D\uDE80")).isEqualTo("%\uD83D\uDE80%");
    }
}
