package com.lean.techgauge.candidate;

import jakarta.validation.constraints.NotNull;

/** {@code version} is the candidate's: an application is part of the candidate. */
record ChangeApplicationStatusRequest(
        @NotNull
        ApplicationStatus status,

        @NotNull
        Long version) {
}
