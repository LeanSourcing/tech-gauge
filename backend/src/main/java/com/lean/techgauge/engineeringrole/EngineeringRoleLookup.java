package com.lean.techgauge.engineeringrole;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Read access to engineering roles for other modules. */
public interface EngineeringRoleLookup {

    Optional<EngineeringRoleReference> find(Long id);

    /** Returns the roles that exist, by ID, in one query. Unknown IDs are left out. */
    Map<Long, EngineeringRoleReference> findAll(Collection<Long> ids);

    /** The IDs of the roles, active or not, at the given seniority level. */
    List<Long> findIdsBySeniorityLevel(Long seniorityLevelId);

    /** The role's competency set in display order; empty for an unknown role. */
    List<RoleCompetencyReference> findCompetencies(Long roleId);
}
