package com.lean.techgauge.candidate;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface CandidateRepository extends JpaRepository<Candidate, Long> {

    /**
     * Candidates whose name or email contains the search term. With a role or a status, only candidates with an
     * application that has both.
     */
    @Query("""
            select c from Candidate c
            where (lower(c.fullName) like lower(:pattern) escape '!' or c.email like lower(:pattern) escape '!')
              and ((:engineeringRoleId is null and :status is null) or exists (
                  select 1 from c.applications a
                  where (:engineeringRoleId is null or a.engineeringRoleId = :engineeringRoleId)
                    and (:status is null or a.status = :status)))
            """)
    Page<Candidate> search(
            @Param("pattern") String pattern,
            @Param("engineeringRoleId") Long engineeringRoleId,
            @Param("status") ApplicationStatus status,
            Pageable pageable);

    /** Emails are stored in lowercase; {@code email} must be too. {@code excludedId} 0 excludes no candidate. */
    @Query("select count(c) > 0 from Candidate c where c.email = :email and c.id <> :excludedId")
    boolean existsOtherWithEmail(@Param("email") String email, @Param("excludedId") Long excludedId);

    @Query("select c from Candidate c join c.applications a where a.id = :applicationId")
    Optional<Candidate> findByApplicationId(@Param("applicationId") Long applicationId);

    /**
     * Locks the candidate for share: every change to the candidate or its applications updates the candidate's row,
     * so they wait until the caller's transaction ends.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select c from Candidate c join c.applications a where a.id = :applicationId")
    Optional<Candidate> findForShareByApplicationId(@Param("applicationId") Long applicationId);
}
