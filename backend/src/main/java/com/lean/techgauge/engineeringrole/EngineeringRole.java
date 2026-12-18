package com.lean.techgauge.engineeringrole;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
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
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "engineering_role")
class EngineeringRole {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String name;

    private String description;

    @Column(nullable = false)
    private UUID seniorityLevelId;

    @Column(nullable = false)
    private int defaultDurationMinutes;

    /** New roles start inactive, because an active role needs competency weights that total 100. */
    @Column(nullable = false)
    private boolean active;

    @Version
    private Long version;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    /**
     * Part of the role's state: any change to it increments the role's version, so that two replacements based on
     * the same version cannot both succeed.
     */
    @ElementCollection
    @CollectionTable(name = "engineering_role_competency", joinColumns = @JoinColumn(name = "engineering_role_id"))
    @OrderBy("displayOrder")
    private List<RoleCompetency> competencies = new ArrayList<>();

    protected EngineeringRole() {
    }

    EngineeringRole(String name, String description, UUID seniorityLevelId, int defaultDurationMinutes) {
        update(name, description, seniorityLevelId, defaultDurationMinutes);
    }

    void update(String name, String description, UUID seniorityLevelId, int defaultDurationMinutes) {
        this.name = name;
        this.description = description;
        this.seniorityLevelId = seniorityLevelId;
        this.defaultDurationMinutes = defaultDurationMinutes;
    }

    /** A new list makes Hibernate delete the old rows before inserting the new ones. */
    void replaceCompetencies(List<RoleCompetency> competencies) {
        this.competencies = new ArrayList<>(competencies);
    }

    void setActive(boolean active) {
        this.active = active;
    }

    int totalWeight() {
        return competencies.stream().mapToInt(RoleCompetency::getWeight).sum();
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

    UUID getSeniorityLevelId() {
        return seniorityLevelId;
    }

    int getDefaultDurationMinutes() {
        return defaultDurationMinutes;
    }

    boolean isActive() {
        return active;
    }

    Long getVersion() {
        return version;
    }

    List<RoleCompetency> getCompetencies() {
        return List.copyOf(competencies);
    }
}
