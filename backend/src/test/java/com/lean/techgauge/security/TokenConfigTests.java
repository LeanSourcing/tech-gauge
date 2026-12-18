package com.lean.techgauge.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class TokenConfigTests {

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void requiresTheKey(String secret) {
        assertThatThrownBy(() -> TokenConfig.parseKey(secret))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageStartingWith("TECHGAUGE_JWT_SECRET is not set.");
    }

    @Test
    void requiresBase64() {
        assertThatThrownBy(() -> TokenConfig.parseKey("not base64 at all!"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("TECHGAUGE_JWT_SECRET is not valid Base64.");
    }

    @Test
    void requiresAtLeast256Bits() {
        String shortKey = Base64.getEncoder().encodeToString(new byte[31]);

        assertThatThrownBy(() -> TokenConfig.parseKey(shortKey))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("TECHGAUGE_JWT_SECRET must decode to at least 32 bytes; it decodes to 31.")
                .message().doesNotContain(shortKey);
    }

    @Test
    void acceptsA256BitKey() {
        String key = Base64.getEncoder().encodeToString(new byte[32]);

        assertThat(TokenConfig.parseKey(" " + key + " ").getAlgorithm()).isEqualTo("HmacSHA256");
    }
}
