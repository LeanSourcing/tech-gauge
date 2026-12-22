package com.lean.techgauge.template;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface InterviewTemplateRepository extends JpaRepository<InterviewTemplate, Long> {

    /** {@code roleIds} applies only when {@code filterByRoles} is true; it must not be empty. */
    @Query("""
            select t from InterviewTemplate t
            where (:engineeringRoleId is null or t.engineeringRoleId = :engineeringRoleId)
              and (:filterByRoles = false or t.engineeringRoleId in :roleIds)
              and (:status is null or t.status = :status)
              and lower(t.name) like lower(:namePattern) escape '!'
            """)
    Page<InterviewTemplate> search(
            @Param("engineeringRoleId") Long engineeringRoleId,
            @Param("filterByRoles") boolean filterByRoles,
            @Param("roleIds") Collection<Long> roleIds,
            @Param("status") TemplateStatus status,
            @Param("namePattern") String namePattern,
            Pageable pageable);

    /**
     * Uses the same case-insensitive comparison as the database's unique index on names of templates that are not
     * archived. {@code excludedId} 0 excludes no template.
     */
    @Query("""
            select count(t) > 0 from InterviewTemplate t
            where t.status <> com.lean.techgauge.template.TemplateStatus.ARCHIVED
              and lower(t.name) = lower(:name)
              and t.id <> :excludedId
            """)
    boolean existsOtherCurrentWithName(@Param("name") String name, @Param("excludedId") Long excludedId);

    List<InterviewTemplate> findByEngineeringRoleIdAndStatusOrderByNameAscIdAsc(Long engineeringRoleId,
            TemplateStatus status);

    /**
     * Locks the template for share: every change to a template, its competencies or its questions increments its
     * version, so it waits until the caller's transaction ends.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select t from InterviewTemplate t where t.id = :id")
    Optional<InterviewTemplate> findForShareById(@Param("id") Long id);
}
