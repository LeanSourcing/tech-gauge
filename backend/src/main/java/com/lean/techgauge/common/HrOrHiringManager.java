package com.lean.techgauge.common;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Requires the HR or the HIRING_MANAGER role, for interview reports. HR reads any report; a hiring manager only those
 * of the interviews they are assigned to, which the service checks.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@PreAuthorize("hasAnyRole('HR', 'HIRING_MANAGER')")
public @interface HrOrHiringManager {
}
