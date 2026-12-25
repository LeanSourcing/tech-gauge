package com.lean.techgauge.reporting;

import com.lean.techgauge.audit.AuditAction;
import com.lean.techgauge.audit.AuditDetails;
import com.lean.techgauge.audit.AuditTrail;
import com.lean.techgauge.common.ConflictException;
import com.lean.techgauge.common.ResourceNotFoundException;
import com.lean.techgauge.interview.InterviewLookup;
import com.lean.techgauge.interview.ReportedInterviewReference;
import com.lean.techgauge.user.UserAccountLookup;
import com.lean.techgauge.user.UserAccountReference;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records and reads the final human hiring decision (RPT H1-H7). Only an assigned hiring manager records it, once,
 * for a completed interview; the application's status stays HR's to change (H5).
 */
@Service
@Transactional(readOnly = true)
class HiringDecisionService {

    private static final Logger log = LoggerFactory.getLogger(HiringDecisionService.class);

    private final HiringDecisionRepository repository;
    private final InterviewLookup interviews;
    private final UserAccountLookup users;
    private final AuditTrail audit;

    HiringDecisionService(HiringDecisionRepository repository, InterviewLookup interviews, UserAccountLookup users,
            AuditTrail audit) {
        this.repository = repository;
        this.interviews = interviews;
        this.users = users;
        this.audit = audit;
    }

    /**
     * Not found for an unknown interview and for a caller who is not one of its hiring managers, as for the report.
     * The interview stays locked until the decision is saved, so a second hiring manager deciding at the same time
     * waits and is then refused (H4).
     */
    @Transactional
    public HiringDecisionResponse record(Long interviewId, Long callerId, RecordHiringDecisionRequest request) {
        ReportedInterviewReference interview = interviews.lockForHiringManager(interviewId, callerId)
                .orElseThrow(() -> new ResourceNotFoundException("Interview", interviewId));
        if (!interview.completed()) {
            throw new ConflictException("A hiring decision can be recorded once the interview is completed.");
        }
        if (repository.existsById(interviewId)) {
            throw new ConflictException("A hiring decision has already been recorded for this interview.");
        }
        HiringDecision saved = repository.save(new HiringDecision(interviewId, request.decision(),
                request.reason().strip(), callerId));
        // The reason stays in the decision (AUD A4)
        audit.record(callerId, AuditAction.HIRING_DECISION_RECORDED, interviewId,
                AuditDetails.create().with("decision", saved.getDecision()));
        log.info("Hiring decision {} recorded for interview {} by {}", saved.getDecision(), interviewId, callerId);
        return toResponse(saved);
    }

    /** The interview's decision, if one is recorded. */
    public Optional<HiringDecisionResponse> find(Long interviewId) {
        return repository.findById(interviewId).map(this::toResponse);
    }

    /** The decisions of several interviews, with one query; interviews without a decision are left out. */
    public Map<Long, HiringDecisionChoice> findChoices(Collection<Long> interviewIds) {
        if (interviewIds.isEmpty()) {
            return Map.of();
        }
        return repository.findDecisions(interviewIds).stream().collect(Collectors.toMap(
                HiringDecisionRepository.DecisionOf::getInterviewId, HiringDecisionRepository.DecisionOf::getDecision));
    }

    private HiringDecisionResponse toResponse(HiringDecision decision) {
        UserAccountReference user = users.find(decision.getDecidedBy())
                .orElseThrow(() -> new IllegalStateException("The user who decided no longer exists."));
        return new HiringDecisionResponse(decision.getDecision(), decision.getReason(),
                new HiringDecisionResponse.DecidedByResponse(user.id(), user.firstName(), user.lastName()),
                decision.getDecidedAt());
    }
}
