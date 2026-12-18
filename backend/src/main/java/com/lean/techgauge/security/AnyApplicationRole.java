package com.lean.techgauge.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.security.access.prepost.PreAuthorize;

/** Requires an application role; being authenticated is not enough. */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@PreAuthorize("hasAnyRole('HR', 'INTERVIEWER', 'TECHNICAL_ADMIN', 'HIRING_MANAGER')")
public @interface AnyApplicationRole {
}
