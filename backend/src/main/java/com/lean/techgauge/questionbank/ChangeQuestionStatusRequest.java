package com.lean.techgauge.questionbank;

import jakarta.validation.constraints.NotNull;

record ChangeQuestionStatusRequest(
        @NotNull
        QuestionStatus status,

        @NotNull
        Long version) {
}
