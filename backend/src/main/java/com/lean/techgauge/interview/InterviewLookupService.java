package com.lean.techgauge.interview;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class InterviewLookupService implements InterviewLookup {

    private final InterviewRepository repository;

    InterviewLookupService(InterviewRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<ScoredInterviewReference> find(Long interviewId) {
        return repository.findById(interviewId).map(ScoredInterviewReference::from);
    }

    @Override
    public Optional<AssignedInterviewReference> findAssigned(Long interviewId, Long userId) {
        return repository.findAssignedById(interviewId, userId, InterviewStatus.VISIBLE_TO_INTERVIEWERS)
                .map(AssignedInterviewReference::from);
    }

    @Override
    @Transactional
    public Optional<AssignedInterviewReference> lockAssigned(Long interviewId, Long userId) {
        return repository.findAssignedForShareById(interviewId, userId, InterviewStatus.VISIBLE_TO_INTERVIEWERS)
                .map(AssignedInterviewReference::from);
    }
}
