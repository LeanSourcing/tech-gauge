package com.lean.techgauge.audit;

/** The kinds of records audit entries refer to (AUD A1); the entry's entity ID is the record's ID. */
public enum AuditEntity {
    USER,
    CANDIDATE,
    CANDIDATE_APPLICATION,
    INTERVIEW,
    EVALUATION,
    /** Identified by the interview's ID, as the decision itself. */
    HIRING_DECISION,
    SENIORITY_LEVEL,
    COMPETENCY,
    ENGINEERING_ROLE,
    QUESTION,
    INTERVIEW_TEMPLATE
}
