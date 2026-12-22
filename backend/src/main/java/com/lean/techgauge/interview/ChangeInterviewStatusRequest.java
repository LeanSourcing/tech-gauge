package com.lean.techgauge.interview;

import jakarta.validation.constraints.NotNull;

record ChangeInterviewStatusRequest(@NotNull InterviewStatus status, @NotNull Long version) {
}
