package com.lean.techgauge.candidate;

import com.lean.techgauge.common.ConflictException;
import com.lean.techgauge.common.EmailRules;
import com.lean.techgauge.common.InvalidFieldException;
import com.lean.techgauge.common.PageQuery;
import com.lean.techgauge.common.PageResponse;
import com.lean.techgauge.common.ResourceNotFoundException;
import com.lean.techgauge.common.SearchPattern;
import com.lean.techgauge.engineeringrole.EngineeringRoleLookup;
import com.lean.techgauge.engineeringrole.EngineeringRoleReference;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Candidates and their applications, for HR.
 *
 * <p>Rules: emails are unique among candidates and stored in lowercase. An application is for an active engineering
 * role and starts as NEW; a candidate has at most one open application per role. Closed applications (HIRED,
 * REJECTED, WITHDRAWN) cannot be changed or reopened. An application's role can change only while it is NEW.
 * Applications are part of the candidate: every change checks and increments the candidate's version.
 *
 * <p>Personal data never appears in messages: a duplicate email is reported without the address.
 */
@Service
@Transactional(readOnly = true)
class CandidateService {

    /** Identity columns start at 1, so no candidate has this ID. */
    private static final Long NO_CANDIDATE = 0L;

    /** Tolerates browsers in time zones ahead of the server's. */
    private static final int APPLIED_ON_MAX_DAYS_AHEAD = 1;

    private static final String DEFAULT_SORT = "fullName";
    private static final Set<String> SORTABLE_FIELDS = Set.of(DEFAULT_SORT, "email", "createdAt", "updatedAt");

    private final CandidateRepository repository;
    private final EngineeringRoleLookup roles;

    CandidateService(CandidateRepository repository, EngineeringRoleLookup roles) {
        this.repository = repository;
        this.roles = roles;
    }

    public PageResponse<CandidateSummaryResponse> list(String search, Long engineeringRoleId, ApplicationStatus status,
            PageQuery pageQuery) {
        Page<Candidate> page = repository.search(SearchPattern.contains(search), engineeringRoleId, status,
                pageQuery.toPageable(SORTABLE_FIELDS, DEFAULT_SORT));
        Map<Long, EngineeringRoleReference> foundRoles = roles.findAll(page.getContent().stream()
                .flatMap(candidate -> candidate.getApplications().stream())
                .map(CandidateApplication::getEngineeringRoleId)
                .toList());
        return PageResponse.from(page.map(candidate -> new CandidateSummaryResponse(candidate.getId(),
                candidate.getFullName(), candidate.getEmail(),
                candidate.getApplications().stream()
                        .map(application -> new ApplicationSummaryResponse(application.getId(),
                                foundRoles.get(application.getEngineeringRoleId()), application.getStatus()))
                        .toList(),
                candidate.getVersion(), candidate.getCreatedAt(), candidate.getUpdatedAt())));
    }

    public CandidateResponse get(Long id) {
        return toResponse(find(id));
    }

    @Transactional
    public CandidateResponse create(CreateCandidateRequest request) {
        String email = EmailRules.normalize(request.email());
        requireUnusedEmail(email, NO_CANDIDATE);
        return save(new Candidate(request.fullName().strip(), email, normalize(request.phone()),
                normalize(request.profileReference()), normalize(request.internalNotes())));
    }

    @Transactional
    public CandidateResponse update(Long id, UpdateCandidateRequest request) {
        Candidate candidate = findForUpdate(id, request.version());
        String email = EmailRules.normalize(request.email());
        requireUnusedEmail(email, id);
        candidate.update(request.fullName().strip(), email, normalize(request.phone()),
                normalize(request.profileReference()), normalize(request.internalNotes()));
        return save(candidate);
    }

    @Transactional
    public CandidateResponse addApplication(Long id, AddApplicationRequest request) {
        Candidate candidate = findForUpdate(id, request.version());
        EngineeringRoleReference role = requireActiveRole(request.engineeringRoleId());
        requireNoOtherOpenApplication(candidate, role, null);
        LocalDate appliedOn = request.appliedOn() != null ? request.appliedOn() : LocalDate.now();
        requirePlausibleDate(appliedOn);
        candidate.addApplication(new CandidateApplication(role.id(), normalize(request.recruitmentReference()),
                appliedOn));
        return save(candidate);
    }

    @Transactional
    public CandidateResponse updateApplication(Long id, Long applicationId, UpdateApplicationRequest request) {
        Candidate candidate = findForUpdate(id, request.version());
        CandidateApplication application = findOpenApplication(candidate, applicationId);
        if (!application.getEngineeringRoleId().equals(request.engineeringRoleId())) {
            if (application.getStatus() != ApplicationStatus.NEW) {
                throw new ConflictException("The role of an application can change only while it is new.");
            }
            EngineeringRoleReference role = requireActiveRole(request.engineeringRoleId());
            requireNoOtherOpenApplication(candidate, role, applicationId);
        }
        requirePlausibleDate(request.appliedOn());
        application.update(request.engineeringRoleId(), normalize(request.recruitmentReference()),
                request.appliedOn());
        candidate.markChanged();
        return save(candidate);
    }

    /** Setting the current status again succeeds without changing the candidate. */
    @Transactional
    public CandidateResponse changeApplicationStatus(Long id, Long applicationId,
            ChangeApplicationStatusRequest request) {
        Candidate candidate = findForUpdate(id, request.version());
        CandidateApplication application = findApplication(candidate, applicationId);
        ApplicationStatus target = request.status();
        if (application.getStatus() == target) {
            return toResponse(candidate);
        }
        if (!application.getStatus().canChangeTo(target)) {
            throw new ConflictException("An application cannot change from %s to %s."
                    .formatted(application.getStatus(), target));
        }
        application.setStatus(target);
        candidate.markChanged();
        return save(candidate);
    }

    private void requireUnusedEmail(String email, Long excludedId) {
        if (repository.existsOtherWithEmail(email, excludedId)) {
            throw new ConflictException("A candidate with this email already exists.");
        }
    }

    private EngineeringRoleReference requireActiveRole(Long roleId) {
        EngineeringRoleReference role = roles.find(roleId).orElseThrow(() -> new InvalidFieldException(
                "engineeringRoleId", "does not refer to an existing engineering role"));
        if (!role.active()) {
            throw new InvalidFieldException("engineeringRoleId", "refers to an inactive engineering role");
        }
        return role;
    }

    /** The database's unique index enforces the same rule for concurrent requests. */
    private static void requireNoOtherOpenApplication(Candidate candidate, EngineeringRoleReference role,
            Long excludedApplicationId) {
        boolean taken = candidate.getApplications().stream()
                .anyMatch(application -> application.getStatus().isOpen()
                        && application.getEngineeringRoleId().equals(role.id())
                        && !application.getId().equals(excludedApplicationId));
        if (taken) {
            throw new ConflictException("The candidate already has an open application for %s."
                    .formatted(role.name()));
        }
    }

    /** Also keeps dates the database cannot store, such as year -999999999, out of it. */
    private static void requirePlausibleDate(LocalDate appliedOn) {
        if (appliedOn.isBefore(CandidateRules.EARLIEST_APPLIED_ON)) {
            throw new InvalidFieldException("appliedOn", "must not be before " + CandidateRules.EARLIEST_APPLIED_ON);
        }
        if (appliedOn.isAfter(LocalDate.now().plusDays(APPLIED_ON_MAX_DAYS_AHEAD))) {
            throw new InvalidFieldException("appliedOn", "must not be in the future");
        }
    }

    private Candidate find(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Candidate", id));
    }

    /** Rejects edits based on outdated data; changes made after this check are caught by the entity's version. */
    private Candidate findForUpdate(Long id, Long expectedVersion) {
        Candidate candidate = find(id);
        if (!candidate.getVersion().equals(expectedVersion)) {
            throw ConflictException.staleVersion();
        }
        return candidate;
    }

    private static CandidateApplication findApplication(Candidate candidate, Long applicationId) {
        return candidate.findApplication(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Application", applicationId));
    }

    private static CandidateApplication findOpenApplication(Candidate candidate, Long applicationId) {
        CandidateApplication application = findApplication(candidate, applicationId);
        if (!application.getStatus().isOpen()) {
            throw new ConflictException("A closed application cannot be changed.");
        }
        return application;
    }

    /** Flushes so that the response contains the new version and the new application's ID. */
    private CandidateResponse save(Candidate candidate) {
        return toResponse(repository.saveAndFlush(candidate));
    }

    private CandidateResponse toResponse(Candidate candidate) {
        Map<Long, EngineeringRoleReference> foundRoles = roles.findAll(candidate.getApplications().stream()
                .map(CandidateApplication::getEngineeringRoleId)
                .toList());
        List<CandidateApplicationResponse> applications = candidate.getApplications().stream()
                .map(application -> new CandidateApplicationResponse(application.getId(),
                        Objects.requireNonNull(foundRoles.get(application.getEngineeringRoleId())),
                        application.getRecruitmentReference(), application.getAppliedOn(), application.getStatus(),
                        application.getCreatedAt(), application.getUpdatedAt()))
                .toList();
        return new CandidateResponse(candidate.getId(), candidate.getFullName(), candidate.getEmail(),
                candidate.getPhone(), candidate.getProfileReference(), candidate.getInternalNotes(), applications,
                candidate.getVersion(), candidate.getCreatedAt(), candidate.getUpdatedAt());
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
