package com.lean.techgauge.security;

import com.lean.techgauge.common.Authenticated;
import com.lean.techgauge.common.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Open to every logged-in user, also one who must still replace a temporary password. */
@RestController
@RequestMapping("/api/v1/me")
@Authenticated
class CurrentUserController {

    private final AuthService service;
    private final RefreshTokenCookie cookie;

    CurrentUserController(AuthService service, RefreshTokenCookie cookie) {
        this.service = service;
        this.cookie = cookie;
    }

    @GetMapping
    public CurrentUserResponse get(Authentication caller) {
        return service.currentUser(CurrentUser.id(caller));
    }

    /** Returns new tokens; all other logins of the user end. */
    @PutMapping("/password")
    public ResponseEntity<TokenResponse> changePassword(
            @Valid @RequestBody ChangePasswordRequest request, Authentication caller) {
        AuthService.Tokens tokens = service.changePassword(CurrentUser.id(caller), request);
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie.create(tokens.refresh())).body(tokens.body());
    }
}
