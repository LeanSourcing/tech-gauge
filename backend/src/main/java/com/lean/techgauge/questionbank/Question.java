package com.lean.techgauge.questionbank;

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
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * A question's metadata. Its content is kept in immutable {@link QuestionVersion}s; the current one is
 * {@link #getCurrentVersionNumber()}. Competencies and seniority levels are referred to by ID only, so that the
 * modules stay independent; the database enforces the references.
 */
@Entity
@Table(name = "question")
class Question {

    /** Loads the collections of a whole page in one query each; the maximum page size is 100. */
    private static final int PAGE_BATCH_SIZE = 100;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private UUID competencyId;

    @Enumerated(EnumType.STRING)
    @Column(name = "question_type", nullable = false)
    private QuestionType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private QuestionDifficulty difficulty;

    @Column(nullable = false)
    private int estimatedDurationMinutes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private QuestionStatus status = QuestionStatus.DRAFT;

    @Column(nullable = false)
    private int currentVersionNumber = 1;

    @Version
    private Long version;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    @ElementCollection
    @CollectionTable(name = "question_seniority_level", joinColumns = @JoinColumn(name = "question_id"))
    @Column(name = "seniority_level_id", nullable = false)
    @BatchSize(size = PAGE_BATCH_SIZE)
    private Set<UUID> seniorityLevelIds = new HashSet<>();

    @ElementCollection
    @CollectionTable(name = "question_tag", joinColumns = @JoinColumn(name = "question_id"))
    @Column(name = "tag", nullable = false)
    @BatchSize(size = PAGE_BATCH_SIZE)
    private Set<String> tags = new HashSet<>();

    protected Question() {
    }

    Question(String title, UUID competencyId, QuestionType type, QuestionDifficulty difficulty,
            int estimatedDurationMinutes, Set<UUID> seniorityLevelIds, Set<String> tags) {
        update(title, competencyId, type, difficulty, estimatedDurationMinutes, seniorityLevelIds, tags);
    }

    void update(String title, UUID competencyId, QuestionType type, QuestionDifficulty difficulty,
            int estimatedDurationMinutes, Set<UUID> seniorityLevelIds, Set<String> tags) {
        this.title = title;
        this.competencyId = competencyId;
        this.type = type;
        this.difficulty = difficulty;
        this.estimatedDurationMinutes = estimatedDurationMinutes;
        replace(this.seniorityLevelIds, seniorityLevelIds);
        replace(this.tags, tags);
    }

    /** Leaves an unchanged collection untouched, so that an edit without changes keeps the question's version. */
    private static <T> void replace(Set<T> current, Set<T> replacement) {
        if (!current.equals(replacement)) {
            current.clear();
            current.addAll(replacement);
        }
    }

    /**
     * Makes the next version number current. The change increments the question's version, so two new versions
     * based on the same question version cannot both be saved.
     */
    int advanceVersion() {
        return ++currentVersionNumber;
    }

    void setStatus(QuestionStatus status) {
        this.status = status;
    }

    UUID getId() {
        return id;
    }

    String getTitle() {
        return title;
    }

    UUID getCompetencyId() {
        return competencyId;
    }

    QuestionType getType() {
        return type;
    }

    QuestionDifficulty getDifficulty() {
        return difficulty;
    }

    int getEstimatedDurationMinutes() {
        return estimatedDurationMinutes;
    }

    QuestionStatus getStatus() {
        return status;
    }

    int getCurrentVersionNumber() {
        return currentVersionNumber;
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

    Set<UUID> getSeniorityLevelIds() {
        return Set.copyOf(seniorityLevelIds);
    }

    Set<String> getTags() {
        return Set.copyOf(tags);
    }
}
