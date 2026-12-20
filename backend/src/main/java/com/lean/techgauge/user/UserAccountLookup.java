package com.lean.techgauge.user;

import java.util.Optional;

/** Read access to user accounts for other modules. */
public interface UserAccountLookup {

    /** Loads the user with the roles in one query. */
    Optional<UserAccountReference> find(Long id);
}
