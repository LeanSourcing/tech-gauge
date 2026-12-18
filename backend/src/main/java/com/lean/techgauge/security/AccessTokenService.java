package com.lean.techgauge.security;

import com.lean.techgauge.user.UserAccountReference;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/**
 * Issues access tokens. The roles in a token are informational for the frontend; every request takes the roles
 * from the database (see {@link UserTokenAuthenticationConverter}).
 */
@Service
class AccessTokenService {

    static final Duration LIFETIME = Duration.ofMinutes(15);

    private final JwtEncoder encoder;

    AccessTokenService(JwtEncoder encoder) {
        this.encoder = encoder;
    }

    AccessToken issue(UserAccountReference user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(LIFETIME);
        List<String> roles = user.mustChangePassword() ? List.of()
                : user.roles().stream().sorted().map(Enum::name).toList();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(TokenConfig.ISSUER)
                .subject(user.id().toString())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim("roles", roles)
                .claim("mustChangePassword", user.mustChangePassword())
                .build();
        String value = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        return new AccessToken(value, expiresAt);
    }

    record AccessToken(String value, Instant expiresAt) {
    }
}
