package com.lean.techgauge.candidate;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class CandidateLookupService implements CandidateLookup {

    private final CandidateRepository repository;

    CandidateLookupService(CandidateRepository repository) {
        this.repository = repository;
    }

    @Override
    public Map<Long, CandidateReference> findAll(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return repository.findAllById(Set.copyOf(ids)).stream()
                .collect(Collectors.toUnmodifiableMap(Candidate::getId,
                        candidate -> new CandidateReference(candidate.getId(), candidate.getFullName())));
    }

    @Override
    public Optional<CandidateApplicationReference> findApplication(Long applicationId) {
        return repository.findByApplicationId(applicationId).map(candidate -> reference(candidate, applicationId));
    }

    @Override
    @Transactional
    public Optional<CandidateApplicationReference> lockApplication(Long applicationId) {
        return repository.findForShareByApplicationId(applicationId)
                .map(candidate -> reference(candidate, applicationId));
    }

    private static CandidateApplicationReference reference(Candidate candidate, Long applicationId) {
        return CandidateApplicationReference.from(candidate, candidate.findApplication(applicationId).orElseThrow());
    }
}
