package com.lean.techgauge.security;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Lengths are limited only to keep requests small; the login checks the rest. {@link #toString()} omits the password. */
record LoginRequest(@NotNull @Size(max = 254) String email, @NotNull @Size(max = 200) String password) {

    @Override
    public String toString() {
        return "LoginRequest[email=%s]".formatted(email);
    }
}
