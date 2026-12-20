package com.lean.techgauge.template;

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
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * A reusable interview structure for one engineering role. The role, competencies and questions are referred to by ID
 * only, so that the modules stay independent; the database enforces the references. Interviews will keep their own
 * copy of what they use, so a template can change without changing them.
 */
@Entity
@Table(name = "interview_template")
class InterviewTemplate {

    /** Loads the collections of a whole page in one query each; the maximum page size is 100. */
    private static final int PAGE_BATCH_SIZE = 100;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    private String description;

    @Column(nullable = false)
    private Long engineeringRoleId;

    @Column(nullable = false)
    private int durationMinutes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TemplateStatus status = TemplateStatus.DRAFT;

    @Version
    private Long version;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    /** Part of the template's state: replacing it increments the template's version. */
    @ElementCollection
    @CollectionTable(name = "interview_template_competency", joinColumns = @JoinColumn(name = "interview_template_id"))
    @OrderBy("displayOrder")
    @BatchSize(size = PAGE_BATCH_SIZE)
    private List<TemplateCompetency> competencies = new ArrayList<>();

    /** Part of the template's state: replacing it increments the template's version. */
    @ElementCollection
    @CollectionTable(name = "interview_template_question", joinColumns = @JoinColumn(name = "interview_template_id"))
    @OrderBy("displayOrder")
    @BatchSize(size = PAGE_BATCH_SIZE)
    private List<TemplateQuestion> questions = new ArrayList<>();

    protected InterviewTemplate() {
    }

    InterviewTemplate(String name, String description, Long engineeringRoleId, int durationMinutes) {
        update(name, description, engineeringRoleId, durationMinutes);
    }

    void update(String name, String description, Long engineeringRoleId, int durationMinutes) {
        this.name = name;
        this.description = description;
        this.engineeringRoleId = engineeringRoleId;
        this.durationMinutes = durationMinutes;
    }

    /** A new list makes Hibernate delete the old rows before inserting the new ones. */
    void replaceCompetencies(List<TemplateCompetency> competencies) {
        this.competencies = new ArrayList<>(competencies);
    }

    /** A new list makes Hibernate delete the old rows before inserting the new ones. */
    void replaceQuestions(List<TemplateQuestion> questions) {
        this.questions = new ArrayList<>(questions);
    }

    void setStatus(TemplateStatus status) {
        this.status = status;
    }

    Long getId() {
        return id;
    }

    String getName() {
        return name;
    }

    String getDescription() {
        return description;
    }

    Long getEngineeringRoleId() {
        return engineeringRoleId;
    }

    int getDurationMinutes() {
        return durationMinutes;
    }

    TemplateStatus getStatus() {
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

    List<TemplateCompetency> getCompetencies() {
        return List.copyOf(competencies);
    }

    List<TemplateQuestion> getQuestions() {
        return List.copyOf(questions);
    }
}
