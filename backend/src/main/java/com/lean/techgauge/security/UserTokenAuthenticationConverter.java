package com.lean.techgauge.security;

import com.lean.techgauge.user.UserAccountLookup;
import com.lean.techgauge.user.UserAccountReference;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Turns a valid access token into the caller's authentication. Loads the user on every request (one query), so
 * that deactivation, password changes and role changes apply immediately: a deactivated user, or a token issued
 * before the user's {@code tokensValidFrom} (password change, password reset or deactivation), is rejected with 401,
 * and the roles come from the database.
 */
@Component
class UserTokenAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final UserAccountLookup users;

    UserTokenAuthenticationConverter(UserAccountLookup users) {
        this.users = users;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        UserAccountReference user = users.find(userId(jwt))
                .filter(UserAccountReference::active)
                .orElseThrow(UserTokenAuthenticationConverter::rejected);
        // Token times have whole seconds, so a token issued in the second of the change is still accepted
        Instant issuedAt = jwt.getIssuedAt();
        if (issuedAt == null || issuedAt.isBefore(user.tokensValidFrom().truncatedTo(ChronoUnit.SECONDS))) {
            throw rejected();
        }
        List<GrantedAuthority> authorities = user.mustChangePassword() ? List.of()
                : user.roles().stream().<GrantedAuthority>map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                        .toList();
        return new JwtAuthenticationToken(jwt, authorities, user.id().toString());
    }

    private static UUID userId(Jwt jwt) {
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException | NullPointerException invalid) {
            throw rejected();
        }
    }

    private static InvalidBearerTokenException rejected() {
        return new InvalidBearerTokenException("The token is no longer valid.");
    }
}
