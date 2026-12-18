package com.lean.techgauge.competency;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class CompetencyLookupService implements CompetencyLookup {

    private final CompetencyRepository repository;

    CompetencyLookupService(CompetencyRepository repository) {
        this.repository = repository;
    }

    @Override
    public Map<UUID, CompetencyReference> findAll(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return repository.findAllById(Set.copyOf(ids)).stream()
                .collect(Collectors.toUnmodifiableMap(Competency::getId, CompetencyReference::from));
    }
}
