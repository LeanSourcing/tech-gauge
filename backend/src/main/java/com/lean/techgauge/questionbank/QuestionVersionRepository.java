package com.lean.techgauge.questionbank;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface QuestionVersionRepository extends JpaRepository<QuestionVersion, Long> {

    Optional<QuestionVersion> findByQuestionIdAndVersionNumber(Long questionId, int versionNumber);

    Optional<QuestionVersion> findByIdAndQuestionId(Long id, Long questionId);

    Page<QuestionVersion> findByQuestionId(Long questionId, Pageable pageable);
}
