package com.lean.techgauge.user;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Read access to user accounts for other modules. */
public interface UserAccountLookup {

    /** Loads the user with the roles in one query. */
    Optional<UserAccountReference> find(Long id);

    /** Returns the users that exist, by ID, with their roles, in one query. Unknown IDs are left out. */
    Map<Long, UserAccountReference> findAll(Collection<Long> ids);

    /** The active users with the role, by last name and first name, with their roles, in one query. */
    List<UserAccountReference> findActiveWithRole(ApplicationRole role);
}
