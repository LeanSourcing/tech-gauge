package com.lean.techgauge.template;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** The complete, ordered question list of a template. The list order becomes the interview order. */
record ReplaceTemplateQuestionsRequest(
        @NotNull
        @Size(max = 50)
        List<@NotNull @Valid TemplateQuestionRequest> questions,

        @NotNull
        Long version) {
}
