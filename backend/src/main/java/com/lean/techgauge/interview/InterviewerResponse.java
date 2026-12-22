package com.lean.techgauge.interview;

/**
 * An assigned interviewer.
 *
 * @param available whether the user is still active and has the INTERVIEWER role; HR replaces those who are not
 */
record InterviewerResponse(Long id, String firstName, String lastName, String email, boolean available) {
}
