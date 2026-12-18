package com.lean.techgauge.security;

import com.lean.techgauge.user.ApplicationRole;
import com.lean.techgauge.user.UserAccountReference;
import java.util.List;
import java.util.UUID;

/**
 * The logged-in user. While {@code mustChangePassword} is true the user has no application roles until the
 * password is changed; {@code roles} lists the roles that the change will grant.
 */
record CurrentUserResponse(
        UUID id, String email, String firstName, String lastName, List<ApplicationRole> roles,
        boolean mustChangePassword) {

    static CurrentUserResponse from(UserAccountReference user) {
        return new CurrentUserResponse(user.id(), user.email(), user.firstName(), user.lastName(),
                user.roles().stream().sorted().toList(), user.mustChangePassword());
    }
}
