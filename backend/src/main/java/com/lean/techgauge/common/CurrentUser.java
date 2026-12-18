package com.lean.techgauge.common;

import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;

/** The logged-in user, whose ID is the principal name. */
public final class CurrentUser {

    private CurrentUser() {
    }

    /**
     * Returns the caller's user ID. Any other principal name is refused, so that rules about one's own account can
     * never be skipped.
     */
    public static UUID id(Authentication caller) {
        try {
            return UUID.fromString(caller.getName());
        } catch (IllegalArgumentException notAUserId) {
            throw new AccessDeniedException("The caller is not identified by a user ID.");
        }
    }
}
