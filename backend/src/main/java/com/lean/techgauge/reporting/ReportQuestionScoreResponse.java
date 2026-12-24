package com.lean.techgauge.reporting;

/**
 * An interviewer's score of one question in the report, by its place and title: a score from 1 to 5, "not asked", or
 * neither (an evaluation submitted before every question had to be marked). Never the interviewer's note, the
 * question's text, expected answer or rubric (RPT P2).
 */
record ReportQuestionScoreResponse(Long questionId, int number, String title, Integer score, boolean notAsked) {
}
