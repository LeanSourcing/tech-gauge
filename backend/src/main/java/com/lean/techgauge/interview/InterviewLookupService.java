package com.lean.techgauge.interview;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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
        return repository.findById(interviewId)
                .map(interview -> ScoredInterviewReference.from(interview, repository.findQuestionIds(interviewId)));
    }

    @Override
    public Optional<AssignedInterviewReference> findAssigned(Long interviewId, Long userId) {
        return repository.findAssignedById(interviewId, userId, InterviewStatus.VISIBLE_TO_INTERVIEWERS)
                .map(interview -> AssignedInterviewReference.from(interview,
                        repository.findQuestionReferences(interviewId)));
    }

    @Override
    @Transactional
    public Optional<AssignedInterviewReference> lockAssigned(Long interviewId, Long userId) {
        return repository.findAssignedForShareById(interviewId, userId, InterviewStatus.VISIBLE_TO_INTERVIEWERS)
                .map(interview -> AssignedInterviewReference.from(interview,
                        repository.findQuestionReferences(interviewId)));
    }

    @Override
    public Optional<ReportedInterviewReference> findReported(Long interviewId) {
        return repository.findById(interviewId).map(ReportedInterviewReference::from);
    }

    @Override
    public boolean isHiringManager(Long interviewId, Long userId) {
        return repository.isHiringManager(interviewId, userId);
    }

    @Override
    @Transactional
    public Optional<ReportedInterviewReference> lockForHiringManager(Long interviewId, Long userId) {
        return repository.findForHiringManagerForUpdateById(interviewId, userId).map(ReportedInterviewReference::from);
    }

    @Override
    public List<InterviewQuestionTitle> findQuestionTitles(Long interviewId) {
        return repository.findQuestionTitles(interviewId);
    }

    @Override
    public Page<ReportedInterviewReference> findCompletedForHiringManager(Long userId, Pageable pageable) {
        return repository.findForHiringManager(userId, InterviewStatus.COMPLETED, pageable)
                .map(ReportedInterviewReference::from);
    }
}
