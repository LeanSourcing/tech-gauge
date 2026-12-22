package com.lean.techgauge.evaluation;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

interface EvaluationRepository extends JpaRepository<Evaluation, Long> {

    Optional<Evaluation> findByIdAndInterviewerUserId(Long id, Long interviewerUserId);

    Optional<Evaluation> findByInterviewIdAndInterviewerUserId(Long interviewId, Long interviewerUserId);

    boolean existsByInterviewIdAndInterviewerUserId(Long interviewId, Long interviewerUserId);

    /** Every evaluation of the interview, drafts included, with the scores in the same query. */
    @EntityGraph(attributePaths = "scores")
    List<Evaluation> findByInterviewId(Long interviewId);
}
