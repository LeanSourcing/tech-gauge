package com.lean.techgauge.candidate;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/** Read access to candidates for other modules: names and applications, never contact details or notes. */
public interface CandidateLookup {

    /** Returns the candidates that exist, by ID, in one query. Unknown IDs are left out. */
    Map<Long, CandidateReference> findAll(Collection<Long> ids);

    /** The application with its candidate's name; empty for an unknown application. */
    Optional<CandidateApplicationReference> findApplication(Long applicationId);

    /**
     * Like {@link #findApplication}, and keeps the candidate and its applications from changing until the
     * transaction ends. Needs a read-write transaction.
     */
    Optional<CandidateApplicationReference> lockApplication(Long applicationId);
}
