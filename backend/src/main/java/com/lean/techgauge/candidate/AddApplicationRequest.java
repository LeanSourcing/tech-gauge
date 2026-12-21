package com.lean.techgauge.candidate;

import com.lean.techgauge.common.TextRules;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** A new application starts as NEW, for an active engineering role. Without {@code appliedOn}, today is used. */
record AddApplicationRequest(
        @NotNull
        Long engineeringRoleId,

        @Size(max = CandidateRules.RECRUITMENT_REFERENCE_MAX_LENGTH)
        @Pattern(regexp = TextRules.SINGLE_LINE, message = TextRules.SINGLE_LINE_MESSAGE)
        String recruitmentReference,

        LocalDate appliedOn,

        /** The candidate's version: an application is part of the candidate. */
        @NotNull
        Long version) {
}
