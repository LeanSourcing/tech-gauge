package com.lean.techgauge.user;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/** An account that can log in to TechGauge. Accounts are deactivated, never deleted. */
@Entity
@Table(name = "app_user")
class UserAccount {

    /** Loads the roles of a whole page in one query; the maximum page size is 100. */
    private static final int PAGE_BATCH_SIZE = 100;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String email;

    @Column(nullable = false)
    private String firstName;

    @Column(nullable = false)
    private String lastName;

    @Column(nullable = false)
    private String passwordHash;

    @Column(nullable = false)
    private boolean mustChangePassword;

    @Column(nullable = false)
    private Instant passwordChangedAt;

    @Column(nullable = false)
    private int failedLoginAttempts;

    private Instant lockedUntil;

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

    /** {@code assigned_at} is filled by the database when a role is added and kept while the role remains. */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "app_user_role", joinColumns = @JoinColumn(name = "user_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false)
    @BatchSize(size = PAGE_BATCH_SIZE)
    private Set<ApplicationRole> roles = new HashSet<>();

    protected UserAccount() {
    }

    UserAccount(String email, String firstName, String lastName, Set<ApplicationRole> roles, String passwordHash) {
        update(email, firstName, lastName);
        replaceRoles(roles);
        setTemporaryPassword(passwordHash);
    }

    void update(String email, String firstName, String lastName) {
        this.email = email;
        this.firstName = firstName;
        this.lastName = lastName;
    }

    /** Changes only the roles that differ, so that kept roles keep their assignment time. */
    void replaceRoles(Set<ApplicationRole> replacement) {
        roles.retainAll(replacement);
        roles.addAll(replacement);
    }

    /** A password set by an administrator: the user must change it, and any lockout ends. */
    void setTemporaryPassword(String passwordHash) {
        this.passwordHash = passwordHash;
        this.mustChangePassword = true;
        this.passwordChangedAt = Instant.now();
        this.failedLoginAttempts = 0;
        this.lockedUntil = null;
    }

    void setActive(boolean active) {
        this.active = active;
    }

    UUID getId() {
        return id;
    }

    String getEmail() {
        return email;
    }

    String getFirstName() {
        return firstName;
    }

    String getLastName() {
        return lastName;
    }

    boolean isMustChangePassword() {
        return mustChangePassword;
    }

    boolean isLocked(Instant now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }

    boolean isActive() {
        return active;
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

    Set<ApplicationRole> getRoles() {
        return roles.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(roles));
    }

    boolean hasRole(ApplicationRole role) {
        return roles.contains(role);
    }
}
