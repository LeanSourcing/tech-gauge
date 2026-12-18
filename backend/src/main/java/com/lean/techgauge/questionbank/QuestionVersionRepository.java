package com.lean.techgauge.questionbank;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface QuestionVersionRepository extends JpaRepository<QuestionVersion, UUID> {

    Optional<QuestionVersion> findByQuestionIdAndVersionNumber(UUID questionId, int versionNumber);

    Optional<QuestionVersion> findByIdAndQuestionId(UUID id, UUID questionId);

    Page<QuestionVersion> findByQuestionId(UUID questionId, Pageable pageable);
}
