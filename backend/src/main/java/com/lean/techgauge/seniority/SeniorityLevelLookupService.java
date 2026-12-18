package com.lean.techgauge.seniority;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class SeniorityLevelLookupService implements SeniorityLevelLookup {

    private final SeniorityLevelRepository repository;

    SeniorityLevelLookupService(SeniorityLevelRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<SeniorityLevelReference> find(UUID id) {
        return repository.findById(id).map(SeniorityLevelReference::from);
    }

    @Override
    public Map<UUID, SeniorityLevelReference> findAll(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return repository.findAllById(Set.copyOf(ids)).stream()
                .collect(Collectors.toUnmodifiableMap(SeniorityLevel::getId, SeniorityLevelReference::from));
    }
}
