package com.lean.techgauge.evaluation;

import jakarta.validation.constraints.NotNull;

/** Submits the evaluation as last saved; {@code version} must be the saved one. */
record SubmitEvaluationRequest(@NotNull Long version) {
}
