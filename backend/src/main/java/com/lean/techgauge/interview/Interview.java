package com.lean.techgauge.interview;

import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * One interview of a candidate's application, created from an active template. The candidate, application, role,
 * template and users are referred to by ID only, so that the modules stay independent; the database enforces the
 * references. The competencies and questions are the interview's own copy, taken at creation and never changed, so
 * that later changes to the template or the question bank never change the interview.
 */
@Entity
@Table(name = "interview")
class Interview {

    /** Loads the interviewers of a whole page in one query; the maximum page size is 100. */
    private static final int PAGE_BATCH_SIZE = 100;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Long candidateId;

    @Column(nullable = false, updatable = false)
    private Long candidateApplicationId;

    @Column(nullable = false, updatable = false)
    private Long engineeringRoleId;

    @Column(name = "interview_template_id", nullable = false, updatable = false)
    private Long templateId;

    @Column(nullable = false, updatable = false)
    private String templateName;

    @Column(nullable = false, updatable = false)
    private long templateVersion;

    private Instant scheduledAt;

    @Column(nullable = false)
    private int durationMinutes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InterviewStatus status = InterviewStatus.DRAFT;

    @Version
    private Long version;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    /**
     * The assigned users. Part of the interview's state: changing it increments the interview's version. Changed in
     * place, so that users who stay assigned keep their {@code assigned_at}, which the database fills.
     */
    @ElementCollection
    @CollectionTable(name = "interview_interviewer", joinColumns = @JoinColumn(name = "interview_id"))
    @Column(name = "user_id", nullable = false)
    @BatchSize(size = PAGE_BATCH_SIZE)
    private Set<Long> interviewerIds = new HashSet<>();

    /**
     * The hiring managers who read the interview's report (RPT P4). Part of the interview's state like the
     * interviewers, changed in place for the same reason.
     */
    @ElementCollection
    @CollectionTable(name = "interview_hiring_manager", joinColumns = @JoinColumn(name = "interview_id"))
    @Column(name = "user_id", nullable = false)
    @BatchSize(size = PAGE_BATCH_SIZE)
    private Set<Long> hiringManagerIds = new HashSet<>();

    @ElementCollection
    @CollectionTable(name = "interview_competency", joinColumns = @JoinColumn(name = "interview_id"))
    @OrderBy("displayOrder")
    private List<InterviewCompetency> competencies = new ArrayList<>();

    @OneToMany(cascade = CascadeType.PERSIST)
    @JoinColumn(name = "interview_id", nullable = false, updatable = false)
    @OrderBy("displayOrder")
    private List<InterviewQuestion> questions = new ArrayList<>();

    protected Interview() {
    }

    Interview(Snapshot snapshot, Instant scheduledAt, int durationMinutes, Collection<Long> interviewerIds) {
        this.candidateId = snapshot.candidateId();
        this.candidateApplicationId = snapshot.candidateApplicationId();
        this.engineeringRoleId = snapshot.engineeringRoleId();
        this.templateId = snapshot.templateId();
        this.templateName = snapshot.templateName();
        this.templateVersion = snapshot.templateVersion();
        this.competencies = new ArrayList<>(snapshot.competencies());
        this.questions = new ArrayList<>(snapshot.questions());
        this.scheduledAt = scheduledAt;
        this.durationMinutes = durationMinutes;
        this.interviewerIds = new HashSet<>(interviewerIds);
    }

    /** What an interview copies at creation and never changes. */
    record Snapshot(
            Long candidateId,
            Long candidateApplicationId,
            Long engineeringRoleId,
            Long templateId,
            String templateName,
            long templateVersion,
            List<InterviewCompetency> competencies,
            List<InterviewQuestion> questions) {
    }

    void reschedule(Instant scheduledAt, int durationMinutes) {
        this.scheduledAt = scheduledAt;
        this.durationMinutes = durationMinutes;
    }

    /** Removes and adds only the users that differ. */
    void replaceHiringManagers(Collection<Long> userIds) {
        hiringManagerIds.retainAll(userIds);
        hiringManagerIds.addAll(userIds);
    }

    /** Removes and adds only the users that differ. */
    void replaceInterviewers(Collection<Long> userIds) {
        interviewerIds.retainAll(userIds);
        interviewerIds.addAll(userIds);
    }

    void setStatus(InterviewStatus status) {
        this.status = status;
    }

    Long getId() {
        return id;
    }

    Long getCandidateId() {
        return candidateId;
    }

    Long getCandidateApplicationId() {
        return candidateApplicationId;
    }

    Long getEngineeringRoleId() {
        return engineeringRoleId;
    }

    Long getTemplateId() {
        return templateId;
    }

    String getTemplateName() {
        return templateName;
    }

    long getTemplateVersion() {
        return templateVersion;
    }

    Instant getScheduledAt() {
        return scheduledAt;
    }

    int getDurationMinutes() {
        return durationMinutes;
    }

    InterviewStatus getStatus() {
        return status;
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

    Set<Long> getInterviewerIds() {
        return Set.copyOf(interviewerIds);
    }

    Set<Long> getHiringManagerIds() {
        return Set.copyOf(hiringManagerIds);
    }

    List<InterviewCompetency> getCompetencies() {
        return List.copyOf(competencies);
    }

    List<InterviewQuestion> getQuestions() {
        return List.copyOf(questions);
    }
}
