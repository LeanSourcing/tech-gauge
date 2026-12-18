package com.lean.techgauge.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/** Signs and checks the access tokens with HS256 and a key from {@code TECHGAUGE_JWT_SECRET}. */
@Configuration(proxyBeanMethods = false)
class TokenConfig {

    static final String ISSUER = "techgauge";

    /** HS256 needs a key of at least 256 bits. */
    private static final int MIN_KEY_BYTES = 32;

    private final SecretKey key;

    TokenConfig(@Value("${techgauge.auth.jwt-secret:}") String secret) {
        this.key = parseKey(secret);
    }

    @Bean
    JwtEncoder jwtEncoder() {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    /** Checks the signature, the expiry (with Spring's default clock skew of 60 seconds) and the issuer. */
    @Bean
    JwtDecoder jwtDecoder() {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(ISSUER));
        return decoder;
    }

    /** Fails the startup with a message that never contains the secret. */
    static SecretKey parseKey(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("TECHGAUGE_JWT_SECRET is not set. Set it to Base64 of at least "
                    + MIN_KEY_BYTES + " random bytes, for example the output of: openssl rand -base64 32");
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(secret.strip());
        } catch (IllegalArgumentException notBase64) {
            throw new IllegalStateException("TECHGAUGE_JWT_SECRET is not valid Base64.");
        }
        if (bytes.length < MIN_KEY_BYTES) {
            throw new IllegalStateException("TECHGAUGE_JWT_SECRET must decode to at least " + MIN_KEY_BYTES
                    + " bytes; it decodes to " + bytes.length + ".");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }
}
