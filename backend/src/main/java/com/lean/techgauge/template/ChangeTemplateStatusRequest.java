package com.lean.techgauge.template;

import jakarta.validation.constraints.NotNull;

record ChangeTemplateStatusRequest(
        @NotNull
        TemplateStatus status,

        @NotNull
        Long version) {
}
