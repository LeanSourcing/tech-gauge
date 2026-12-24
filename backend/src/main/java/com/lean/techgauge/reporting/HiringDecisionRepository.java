package com.lean.techgauge.reporting;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface HiringDecisionRepository extends JpaRepository<HiringDecision, Long> {

    /** The decisions of several interviews, with one query, for a page of reports. */
    @Query("select d.interviewId as interviewId, d.decision as decision from HiringDecision d "
            + "where d.interviewId in :ids")
    List<DecisionOf> findDecisions(@Param("ids") Collection<Long> interviewIds);

    interface DecisionOf {
        Long getInterviewId();

        HiringDecisionChoice getDecision();
    }
}
