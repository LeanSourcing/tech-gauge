package com.lean.techgauge.interview;

/**
 * An assigned hiring manager, who reads the interview's report (RPT P4).
 *
 * @param available whether the user is still active and has the HIRING_MANAGER role; without it, the user cannot read
 *                  the report, and HR replaces them
 */
record HiringManagerResponse(Long id, String firstName, String lastName, String email, boolean available) {
}
