package com.lean.techgauge.candidate;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * A person in one or more recruitment processes (applications). Contains personal data: never logged, and the
 * internal notes are only part of the details. There is no {@code toString} with the fields on purpose.
 */
@Entity
@Table(name = "candidate")
class Candidate {

    /** Loads the applications of a whole page in one query; the maximum page size is 100. */
    private static final int PAGE_BATCH_SIZE = 100;

    /** By application date; on the same day, the application added last first. */
    private static final Comparator<CandidateApplication> NEWEST_FIRST = Comparator
            .comparing(CandidateApplication::getAppliedOn)
            .thenComparing(CandidateApplication::getId, Comparator.nullsLast(Comparator.naturalOrder()))
            .reversed();

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String fullName;

    @Column(nullable = false)
    private String email;

    private String phone;

    private String profileReference;

    private String internalNotes;

    @Version
    private Long version;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    /** Newest first. Part of the candidate's state: every change increments the candidate's version. */
    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "candidate_id", nullable = false, updatable = false)
    @OrderBy("appliedOn desc, id desc")
    @BatchSize(size = PAGE_BATCH_SIZE)
    private List<CandidateApplication> applications = new ArrayList<>();

    protected Candidate() {
    }

    Candidate(String fullName, String email, String phone, String profileReference, String internalNotes) {
        update(fullName, email, phone, profileReference, internalNotes);
    }

    void update(String fullName, String email, String phone, String profileReference, String internalNotes) {
        this.fullName = fullName;
        this.email = email;
        this.phone = phone;
        this.profileReference = profileReference;
        this.internalNotes = internalNotes;
    }

    void addApplication(CandidateApplication application) {
        applications.add(application);
        markChanged();
    }

    Optional<CandidateApplication> findApplication(Long applicationId) {
        return applications.stream().filter(application -> application.getId().equals(applicationId)).findFirst();
    }

    /**
     * Records that an application changed. Changes to an application's own fields do not make the candidate dirty,
     * so this does; the candidate's version then guards the whole candidate, applications included.
     */
    void markChanged() {
        updatedAt = Instant.now();
    }

    Long getId() {
        return id;
    }

    String getFullName() {
        return fullName;
    }

    String getEmail() {
        return email;
    }

    String getPhone() {
        return phone;
    }

    String getProfileReference() {
        return profileReference;
    }

    String getInternalNotes() {
        return internalNotes;
    }

    Long getVersion() {
        return version;
    }

    Instant getCreatedAt() {
        return createdAt;
    }

    Instant getUpdatedAt() {
        return updatedAt;
    }

    /** Newest first, also right after a change, when the loaded list is not sorted again. */
    List<CandidateApplication> getApplications() {
        return applications.stream().sorted(NEWEST_FIRST).toList();
    }
}
