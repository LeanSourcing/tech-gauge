package com.lean.techgauge.candidate;

/**
 * An application as other modules see it.
 *
 * @param inProgress whether the application is NEW or IN_PROCESS: neither on hold nor closed
 */
public record CandidateApplicationReference(
        Long id, Long candidateId, String candidateFullName, Long engineeringRoleId, boolean inProgress) {

    static CandidateApplicationReference from(Candidate candidate, CandidateApplication application) {
        ApplicationStatus status = application.getStatus();
        return new CandidateApplicationReference(application.getId(), candidate.getId(), candidate.getFullName(),
                application.getEngineeringRoleId(),
                status == ApplicationStatus.NEW || status == ApplicationStatus.IN_PROCESS);
    }
}
