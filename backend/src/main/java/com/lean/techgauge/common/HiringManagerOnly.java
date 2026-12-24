package com.lean.techgauge.common;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Requires the HIRING_MANAGER role. The role alone gives no access to an interview: the service also checks that the
 * caller is assigned to it as a hiring manager.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@PreAuthorize("hasRole('HIRING_MANAGER')")
public @interface HiringManagerOnly {
}
