package com.lean.techgauge.user;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Never contains password data. {@code locked} means that failed logins temporarily block the account. */
record UserResponse(
        UUID id,
        String email,
        String firstName,
        String lastName,
        List<ApplicationRole> roles,
        boolean active,
        boolean mustChangePassword,
        boolean locked,
        Long version,
        Instant createdAt,
        Instant updatedAt) {

    static UserResponse from(UserAccount user, Instant now) {
        return new UserResponse(user.getId(), user.getEmail(), user.getFirstName(), user.getLastName(),
                user.getRoles().stream().sorted().toList(), user.isActive(), user.isMustChangePassword(),
                user.isLocked(now), user.getVersion(), user.getCreatedAt(), user.getUpdatedAt());
    }
}
