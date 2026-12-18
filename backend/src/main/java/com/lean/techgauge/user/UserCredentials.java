package com.lean.techgauge.user;

import java.util.Optional;
import java.util.UUID;

/** Password checks for the login. Password hashes never leave this module. */
public interface UserCredentials {

    /**
     * Checks an email and password. Every failure looks the same to the caller: unknown email, wrong password,
     * deactivated or locked account. Failures are counted, and repeated failures lock the account for a while.
     */
    Optional<UserAccountReference> authenticate(String email, String password);

    /**
     * Replaces the user's password after checking the current one. A wrong current password counts as a failed
     * login.
     *
     * @throws com.lean.techgauge.common.InvalidFieldException if a password is wrong or breaks the rules
     */
    UserAccountReference changePassword(UUID userId, String currentPassword, String newPassword);
}
