package com.lean.techgauge.user;

import java.util.Optional;
import java.util.UUID;

/** Read access to user accounts for other modules. */
public interface UserAccountLookup {

    /** Loads the user with the roles in one query. */
    Optional<UserAccountReference> find(UUID id);
}
