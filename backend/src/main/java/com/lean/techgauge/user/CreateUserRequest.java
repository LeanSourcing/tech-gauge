package com.lean.techgauge.user;

import com.lean.techgauge.common.TextRules;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Set;

/** The user must change {@code temporaryPassword} at the first login. {@link #toString()} leaves the password out. */
record CreateUserRequest(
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

        @NotEmpty
        Set<@NotNull ApplicationRole> roles,

        @NotNull
        @Size(min = UserRules.PASSWORD_MIN_LENGTH, max = UserRules.PASSWORD_MAX_LENGTH)
        String temporaryPassword) {

    @Override
    public String toString() {
        return "CreateUserRequest[email=%s, roles=%s]".formatted(email, roles);
    }
}
