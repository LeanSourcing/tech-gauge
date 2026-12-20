package com.lean.techgauge.engineeringrole;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class EngineeringRoleLookupService implements EngineeringRoleLookup {

    private final EngineeringRoleRepository repository;

    EngineeringRoleLookupService(EngineeringRoleRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<EngineeringRoleReference> find(Long id) {
        return repository.findById(id).map(EngineeringRoleReference::from);
    }

    @Override
    public Map<Long, EngineeringRoleReference> findAll(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return repository.findAllById(Set.copyOf(ids)).stream()
                .collect(Collectors.toUnmodifiableMap(EngineeringRole::getId, EngineeringRoleReference::from));
    }

    @Override
    public List<Long> findIdsBySeniorityLevel(Long seniorityLevelId) {
        return repository.findIdsBySeniorityLevelId(seniorityLevelId);
    }

    @Override
    public List<RoleCompetencyReference> findCompetencies(Long roleId) {
        return repository.findById(roleId)
                .map(role -> role.getCompetencies().stream().map(RoleCompetencyReference::from).toList())
                .orElse(List.of());
    }
}
