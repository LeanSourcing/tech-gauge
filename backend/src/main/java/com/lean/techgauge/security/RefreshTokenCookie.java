package com.lean.techgauge.security;

import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * The refresh token cookie: not readable by JavaScript, sent only to the login endpoints and never with requests
 * from other sites.
 */
@Component
class RefreshTokenCookie {

    static final String NAME = "techgauge_refresh";
    static final String PATH = "/api/v1/auth";

    private final boolean secure;

    RefreshTokenCookie(@Value("${techgauge.auth.secure-cookie:true}") boolean secure) {
        this.secure = secure;
    }

    String create(RefreshTokenService.IssuedToken token) {
        Duration maxAge = Duration.between(Instant.now(), token.expiresAt());
        return cookie(token.value(), maxAge.isNegative() ? Duration.ZERO : maxAge);
    }

    String clear() {
        return cookie("", Duration.ZERO);
    }

    private String cookie(String value, Duration maxAge) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Strict")
                .path(PATH)
                .maxAge(maxAge)
                .build()
                .toString();
    }
}
