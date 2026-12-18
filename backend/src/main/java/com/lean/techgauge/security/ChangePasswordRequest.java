package com.lean.techgauge.security;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The new password follows the user password rules (12 to 64 characters). {@link #toString()} omits both. */
record ChangePasswordRequest(
        @NotNull @Size(max = 200) String currentPassword,
        @NotNull @Size(min = 12, max = 64) String newPassword) {

    @Override
    public String toString() {
        return "ChangePasswordRequest[]";
    }
}
