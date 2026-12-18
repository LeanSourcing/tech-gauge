package com.lean.techgauge.questionbank;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface QuestionRepository extends JpaRepository<Question, UUID> {

    @Query("""
            select q from Question q
            where (:competencyId is null or q.competencyId = :competencyId)
              and (:seniorityLevelId is null or :seniorityLevelId member of q.seniorityLevelIds)
              and (:type is null or q.type = :type)
              and (:difficulty is null or q.difficulty = :difficulty)
              and (:status is null or q.status = :status)
              and (:tag is null or :tag member of q.tags)
              and lower(q.title) like lower(:titlePattern) escape '!'
            """)
    Page<Question> search(
            @Param("competencyId") UUID competencyId,
            @Param("seniorityLevelId") UUID seniorityLevelId,
            @Param("type") QuestionType type,
            @Param("difficulty") QuestionDifficulty difficulty,
            @Param("status") QuestionStatus status,
            @Param("tag") String tag,
            @Param("titlePattern") String titlePattern,
            Pageable pageable);
}
