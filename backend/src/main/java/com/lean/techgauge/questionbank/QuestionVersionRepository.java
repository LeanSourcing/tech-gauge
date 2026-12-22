package com.lean.techgauge.questionbank;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface QuestionVersionRepository extends JpaRepository<QuestionVersion, Long> {

    Optional<QuestionVersion> findByQuestionIdAndVersionNumber(Long questionId, int versionNumber);

    Optional<QuestionVersion> findByIdAndQuestionId(Long id, Long questionId);

    Page<QuestionVersion> findByQuestionId(Long questionId, Pageable pageable);

    /** The current version of each of the given questions, in one query. */
    @Query("""
            select v from QuestionVersion v, Question q
            where q.id in :questionIds
              and v.questionId = q.id
              and v.versionNumber = q.currentVersionNumber
            """)
    List<QuestionVersion> findCurrentByQuestionIds(@Param("questionIds") Collection<Long> questionIds);

    /** The versions with their follow-up questions, in one query. */
    @Query("select distinct v from QuestionVersion v left join fetch v.followUpQuestions where v.id in :ids")
    List<QuestionVersion> findWithFollowUpsByIdIn(@Param("ids") Collection<Long> ids);
}
