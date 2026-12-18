package com.lean.techgauge.user;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * A user as other modules see it: no password data.
 *
 * @param tokensValidFrom tokens issued before this time are invalid (set by password changes, password resets and
 *     deactivation)
 */
public record UserAccountReference(
        UUID id,
        String email,
        String firstName,
        String lastName,
        Set<ApplicationRole> roles,
        boolean active,
        boolean mustChangePassword,
        Instant tokensValidFrom) {

    static UserAccountReference from(UserAccount user) {
        return new UserAccountReference(user.getId(), user.getEmail(), user.getFirstName(), user.getLastName(),
                user.getRoles(), user.isActive(), user.isMustChangePassword(), user.getTokensValidFrom());
    }
}
