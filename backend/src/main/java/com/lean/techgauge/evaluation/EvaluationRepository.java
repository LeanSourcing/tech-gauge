package com.lean.techgauge.evaluation;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface EvaluationRepository extends JpaRepository<Evaluation, Long> {

    Optional<Evaluation> findByIdAndInterviewerUserId(Long id, Long interviewerUserId);

    Optional<Evaluation> findByInterviewIdAndInterviewerUserId(Long interviewId, Long interviewerUserId);

    boolean existsByInterviewIdAndInterviewerUserId(Long interviewId, Long interviewerUserId);
}
