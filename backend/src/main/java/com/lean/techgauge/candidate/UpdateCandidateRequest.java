package com.lean.techgauge.candidate;

import com.lean.techgauge.common.EmailRules;
import com.lean.techgauge.common.TextRules;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Replaces the candidate's own fields; omitted optional fields are cleared. Applications have their own endpoints.
 * {@link #toString()} leaves the personal data out, so that it never reaches a log.
 */
record UpdateCandidateRequest(
        @NotNull
        @Size(max = CandidateRules.FULL_NAME_MAX_LENGTH)
        @Pattern(regexp = TextRules.SINGLE_LINE, message = TextRules.SINGLE_LINE_MESSAGE)
        String fullName,

        @NotNull
        @Size(max = EmailRules.MAX_LENGTH)
        @Email(message = EmailRules.MESSAGE)
        @Pattern(regexp = EmailRules.PATTERN, message = EmailRules.MESSAGE)
        String email,

        @Size(max = CandidateRules.PHONE_MAX_LENGTH)
        @Pattern(regexp = CandidateRules.PHONE, message = CandidateRules.PHONE_MESSAGE)
        String phone,

        @Size(max = CandidateRules.PROFILE_REFERENCE_MAX_LENGTH)
        @Pattern(regexp = TextRules.SINGLE_LINE, message = TextRules.SINGLE_LINE_MESSAGE)
        String profileReference,

        @Size(max = CandidateRules.INTERNAL_NOTES_MAX_LENGTH)
        @Pattern(regexp = TextRules.MULTI_LINE, message = TextRules.MULTI_LINE_MESSAGE)
        String internalNotes,

        @NotNull
        Long version) {

    @Override
    public String toString() {
        return "UpdateCandidateRequest[personal data omitted]";
    }
}
