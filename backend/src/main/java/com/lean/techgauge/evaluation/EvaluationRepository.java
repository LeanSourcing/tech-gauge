package com.lean.techgauge.evaluation;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface EvaluationRepository extends JpaRepository<Evaluation, Long> {

    Optional<Evaluation> findByIdAndInterviewerUserId(Long id, Long interviewerUserId);

    Optional<Evaluation> findByInterviewIdAndInterviewerUserId(Long interviewId, Long interviewerUserId);

    boolean existsByInterviewIdAndInterviewerUserId(Long interviewId, Long interviewerUserId);

    /** Every evaluation of the interview, drafts included, with the scores in the same query. */
    @EntityGraph(attributePaths = "scores")
    List<Evaluation> findByInterviewId(Long interviewId);

    /** How many evaluations each interview has in the status; interviews without any are left out. */
    @Query("""
            select new com.lean.techgauge.evaluation.InterviewEvaluationCount(e.interviewId, count(e))
            from Evaluation e
            where e.interviewId in :interviewIds
              and e.status = :status
            group by e.interviewId
            """)
    List<InterviewEvaluationCount> countByInterview(
            @Param("interviewIds") Collection<Long> interviewIds,
            @Param("status") EvaluationStatus status);
}
