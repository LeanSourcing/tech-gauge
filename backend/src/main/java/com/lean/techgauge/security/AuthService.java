package com.lean.techgauge.security;

import com.lean.techgauge.common.UnauthenticatedException;
import com.lean.techgauge.user.UserAccountLookup;
import com.lean.techgauge.user.UserAccountReference;
import com.lean.techgauge.user.UserCredentials;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Login, token refresh, logout and password change. */
@Service
class AuthService {

    private final UserCredentials credentials;
    private final UserAccountLookup users;
    private final AccessTokenService accessTokens;
    private final RefreshTokenService refreshTokens;

    AuthService(UserCredentials credentials, UserAccountLookup users, AccessTokenService accessTokens,
            RefreshTokenService refreshTokens) {
        this.credentials = credentials;
        this.users = users;
        this.accessTokens = accessTokens;
        this.refreshTokens = refreshTokens;
    }

    Tokens login(LoginRequest request) {
        UserAccountReference user = credentials.authenticate(request.email(), request.password())
                .orElseThrow(() -> new UnauthenticatedException("Invalid email or password."));
        return tokens(user, refreshTokens.issue(user.id()));
    }

    /** {@code refresh} of the result is null when the client should keep its current refresh token. */
    Tokens refresh(String refreshToken) {
        RefreshTokenService.Rotation rotation = refreshToken == null ? null
                : refreshTokens.rotate(refreshToken).orElse(null);
        if (rotation == null) {
            throw new UnauthenticatedException("Your login has ended. Log in again.");
        }
        return tokens(rotation.user(), rotation.next());
    }

    void logout(String refreshToken) {
        if (refreshToken != null) {
            refreshTokens.revoke(refreshToken);
        }
    }

    CurrentUserResponse currentUser(UUID userId) {
        return users.find(userId).map(CurrentUserResponse::from)
                .orElseThrow(() -> new IllegalStateException("Missing user " + userId));
    }

    /** Starts a new login and ends all others, including logins on other devices. */
    Tokens changePassword(UUID userId, ChangePasswordRequest request) {
        UserAccountReference user = credentials.changePassword(userId, request.currentPassword(),
                request.newPassword());
        RefreshTokenService.IssuedToken refresh = refreshTokens.issue(userId);
        refreshTokens.revokeOtherFamilies(userId, refresh.familyId());
        return tokens(user, refresh);
    }

    private Tokens tokens(UserAccountReference user, RefreshTokenService.IssuedToken refresh) {
        return new Tokens(TokenResponse.of(accessTokens.issue(user), CurrentUserResponse.from(user)), refresh);
    }

    record Tokens(TokenResponse body, RefreshTokenService.IssuedToken refresh) {
    }
}
