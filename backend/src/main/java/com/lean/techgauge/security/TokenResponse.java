package com.lean.techgauge.security;

/** The refresh token is not part of the body; it is sent as an {@code HttpOnly} cookie. */
record TokenResponse(String accessToken, String tokenType, long expiresIn, CurrentUserResponse user) {

    static TokenResponse of(AccessTokenService.AccessToken token, CurrentUserResponse user) {
        return new TokenResponse(token.value(), "Bearer", AccessTokenService.LIFETIME.toSeconds(), user);
    }

    @Override
    public String toString() {
        return "TokenResponse[user=%s]".formatted(user.id());
    }
}
