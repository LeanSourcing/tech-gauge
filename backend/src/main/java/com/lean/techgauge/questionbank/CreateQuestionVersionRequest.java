package com.lean.techgauge.questionbank;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** Adds a content version. {@code version} is the question's current version, not a content version number. */
record CreateQuestionVersionRequest(
        @NotNull
        @Valid
        QuestionContentRequest content,

        @NotNull
        Long version) {
}
