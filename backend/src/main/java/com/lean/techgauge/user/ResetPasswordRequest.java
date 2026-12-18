package com.lean.techgauge.user;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The user must change {@code temporaryPassword} at the next login. {@link #toString()} leaves the password out. */
record ResetPasswordRequest(
        @NotNull
        @Size(min = UserRules.PASSWORD_MIN_LENGTH, max = UserRules.PASSWORD_MAX_LENGTH)
        String temporaryPassword,

        @NotNull
        Long version) {

    @Override
    public String toString() {
        return "ResetPasswordRequest[version=%d]".formatted(version);
    }
}
