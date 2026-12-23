package com.lean.techgauge.interview;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface InterviewRepository extends JpaRepository<Interview, Long> {

    /** {@code from} is inclusive and {@code to} exclusive; with either, interviews without a time are left out. */
    @Query("""
            select i from Interview i
            where (:status is null or i.status = :status)
              and (:candidateId is null or i.candidateId = :candidateId)
              and (:interviewerUserId is null or :interviewerUserId member of i.interviewerIds)
              and (cast(:from as Instant) is null or i.scheduledAt >= :from)
              and (cast(:to as Instant) is null or i.scheduledAt < :to)
            """)
    Page<Interview> search(
            @Param("status") InterviewStatus status,
            @Param("candidateId") Long candidateId,
            @Param("interviewerUserId") Long interviewerUserId,
            @Param("from") Instant from,
            @Param("to") Instant to,
            Pageable pageable);

    /** The interviews the user is assigned to, in the given statuses. */
    @Query("""
            select i from Interview i
            where :userId member of i.interviewerIds
              and i.status in :statuses
            """)
    Page<Interview> findAssignedPage(
            @Param("userId") Long userId,
            @Param("statuses") Collection<InterviewStatus> statuses,
            Pageable pageable);

    /** The interview, only if the user is assigned to it and it is in one of the given statuses. */
    @Query("""
            select i from Interview i
            where i.id = :id
              and :userId member of i.interviewerIds
              and i.status in :statuses
            """)
    Optional<Interview> findAssignedById(
            @Param("id") Long id,
            @Param("userId") Long userId,
            @Param("statuses") Collection<InterviewStatus> statuses);

    /** The IDs of the interview's questions, in their order, without their content. */
    @Query("""
            select q.questionId from Interview i join i.questions q
            where i.id = :id
            order by q.displayOrder
            """)
    List<Long> findQuestionIds(@Param("id") Long id);

    /** The interview's questions with their competencies, in their order, without their content. */
    @Query("""
            select new com.lean.techgauge.interview.InterviewQuestionReference(q.questionId, q.competencyId)
            from Interview i join i.questions q
            where i.id = :id
            order by q.displayOrder
            """)
    List<InterviewQuestionReference> findQuestionReferences(@Param("id") Long id);

    /**
     * Like {@link #findAssignedById}, and locks the interview for share: changing its status or interviewers updates
     * its row, so such a change waits until the caller's transaction ends.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("""
            select i from Interview i
            where i.id = :id
              and :userId member of i.interviewerIds
              and i.status in :statuses
            """)
    Optional<Interview> findAssignedForShareById(
            @Param("id") Long id,
            @Param("userId") Long userId,
            @Param("statuses") Collection<InterviewStatus> statuses);
}
