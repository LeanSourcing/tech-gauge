package com.lean.techgauge.common;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import com.lean.techgauge.security.SecurityConfig;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Open to callers without a token. The path must also be listed in {@link SecurityConfig}; the annotation makes the
 * decision visible on the endpoint.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@PreAuthorize("permitAll()")
public @interface PublicEndpoint {
}
