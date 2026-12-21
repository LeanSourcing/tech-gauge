package com.lean.techgauge.candidate;

import com.lean.techgauge.common.TextRules;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Replaces an open application's fields; an omitted reference is cleared. The role can change only while the
 * application is NEW.
 */
record UpdateApplicationRequest(
        @NotNull
        Long engineeringRoleId,

        @Size(max = CandidateRules.RECRUITMENT_REFERENCE_MAX_LENGTH)
        @Pattern(regexp = TextRules.SINGLE_LINE, message = TextRules.SINGLE_LINE_MESSAGE)
        String recruitmentReference,

        @NotNull
        LocalDate appliedOn,

        /** The candidate's version: an application is part of the candidate. */
        @NotNull
        Long version) {
}
