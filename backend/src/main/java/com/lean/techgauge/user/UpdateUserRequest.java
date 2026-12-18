package com.lean.techgauge.user;

import com.lean.techgauge.common.TextRules;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

record UpdateUserRequest(
        @NotNull
        @Size(max = UserRules.EMAIL_MAX_LENGTH)
        @Email(message = UserRules.EMAIL_MESSAGE)
        @Pattern(regexp = UserRules.EMAIL, message = UserRules.EMAIL_MESSAGE)
        String email,

        @NotNull
        @Size(max = UserRules.NAME_MAX_LENGTH)
        @Pattern(regexp = TextRules.SINGLE_LINE, message = TextRules.SINGLE_LINE_MESSAGE)
        String firstName,

        @NotNull
        @Size(max = UserRules.NAME_MAX_LENGTH)
        @Pattern(regexp = TextRules.SINGLE_LINE, message = TextRules.SINGLE_LINE_MESSAGE)
        String lastName,

        @NotNull
        Long version) {
}
