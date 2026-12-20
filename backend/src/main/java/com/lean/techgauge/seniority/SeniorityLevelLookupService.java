package com.lean.techgauge.seniority;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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
    public Optional<SeniorityLevelReference> find(Long id) {
        return repository.findById(id).map(SeniorityLevelReference::from);
    }

    @Override
    public Map<Long, SeniorityLevelReference> findAll(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return repository.findAllById(Set.copyOf(ids)).stream()
                .collect(Collectors.toUnmodifiableMap(SeniorityLevel::getId, SeniorityLevelReference::from));
    }
}
