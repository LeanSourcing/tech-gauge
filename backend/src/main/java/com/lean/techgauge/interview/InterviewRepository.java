package com.lean.techgauge.interview;

import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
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
}
