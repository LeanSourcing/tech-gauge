package com.lean.techgauge.security;

import com.lean.techgauge.common.PublicEndpoint;
import com.lean.techgauge.common.UnauthenticatedException;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The access token is returned in the body and the refresh token in an {@code HttpOnly} cookie. */
@RestController
@RequestMapping(RefreshTokenCookie.PATH)
@PublicEndpoint
class AuthController {

    private final AuthService service;
    private final RefreshTokenCookie cookie;

    AuthController(AuthService service, RefreshTokenCookie cookie) {
        this.service = service;
        this.cookie = cookie;
    }

    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest request) {
        return withTokens(service.login(request));
    }

    /** Uses the refresh token cookie. A failed refresh also clears the cookie. */
    @PostMapping("/refresh")
    public ResponseEntity<TokenResponse> refresh(
            @CookieValue(name = RefreshTokenCookie.NAME, required = false) String refreshToken,
            HttpServletResponse response) {
        try {
            return withTokens(service.refresh(refreshToken));
        } catch (UnauthenticatedException ended) {
            response.addHeader(HttpHeaders.SET_COOKIE, cookie.clear());
            throw ended;
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(name = RefreshTokenCookie.NAME, required = false) String refreshToken) {
        service.logout(refreshToken);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie.clear()).build();
    }

    private ResponseEntity<TokenResponse> withTokens(AuthService.Tokens tokens) {
        ResponseEntity.BodyBuilder response = ResponseEntity.ok();
        if (tokens.refresh() != null) {
            response.header(HttpHeaders.SET_COOKIE, cookie.create(tokens.refresh()));
        }
        return response.body(tokens.body());
    }
}
