package com.lean.techgauge.competency;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "competency")
class Competency {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String name;

    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CompetencyCategory category;

    @Column(nullable = false)
    private String evaluationCriteria;

    @Column(nullable = false)
    private boolean active = true;

    @Version
    private Long version;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    protected Competency() {
    }

    Competency(String name, String description, CompetencyCategory category, String evaluationCriteria) {
        update(name, description, category, evaluationCriteria);
    }

    void update(String name, String description, CompetencyCategory category, String evaluationCriteria) {
        this.name = name;
        this.description = description;
        this.category = category;
        this.evaluationCriteria = evaluationCriteria;
    }

    void setActive(boolean active) {
        this.active = active;
    }

    UUID getId() {
        return id;
    }

    String getName() {
        return name;
    }

    String getDescription() {
        return description;
    }

    CompetencyCategory getCategory() {
        return category;
    }

    String getEvaluationCriteria() {
        return evaluationCriteria;
    }

    boolean isActive() {
        return active;
    }

    Long getVersion() {
        return version;
    }
}
