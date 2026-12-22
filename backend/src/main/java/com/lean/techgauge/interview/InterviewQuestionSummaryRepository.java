package com.lean.techgauge.interview;

import java.util.List;
import org.springframework.data.repository.Repository;

interface InterviewQuestionSummaryRepository extends Repository<InterviewQuestionSummary, Long> {

    List<InterviewQuestionSummary> findByInterviewIdOrderByDisplayOrder(Long interviewId);
}
