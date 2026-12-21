package com.lean.techgauge.candidate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * One recruitment process of a candidate, for one engineering role, referred to by ID only. Part of the candidate:
 * changes go through it and increment the candidate's version.
 */
@Entity
@Table(name = "candidate_application")
class CandidateApplication {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long engineeringRoleId;

    private String recruitmentReference;

    @Column(nullable = false)
    private LocalDate appliedOn;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ApplicationStatus status = ApplicationStatus.NEW;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    protected CandidateApplication() {
    }

    CandidateApplication(Long engineeringRoleId, String recruitmentReference, LocalDate appliedOn) {
        update(engineeringRoleId, recruitmentReference, appliedOn);
    }

    void update(Long engineeringRoleId, String recruitmentReference, LocalDate appliedOn) {
        this.engineeringRoleId = engineeringRoleId;
        this.recruitmentReference = recruitmentReference;
        this.appliedOn = appliedOn;
    }

    void setStatus(ApplicationStatus status) {
        this.status = status;
    }

    Long getId() {
        return id;
    }

    Long getEngineeringRoleId() {
        return engineeringRoleId;
    }

    String getRecruitmentReference() {
        return recruitmentReference;
    }

    LocalDate getAppliedOn() {
        return appliedOn;
    }

    ApplicationStatus getStatus() {
        return status;
    }

    Instant getCreatedAt() {
        return createdAt;
    }

    Instant getUpdatedAt() {
        return updatedAt;
    }
}
