package com.lean.techgauge.common;

import jakarta.validation.constraints.NotNull;

public record ChangeStatusRequest(@NotNull Boolean active, @NotNull Long version) {
}
