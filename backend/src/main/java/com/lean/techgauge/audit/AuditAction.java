package com.lean.techgauge.audit;

/**
 * The audited operations (AUD A6), each about one kind of record. The details named here are what the entry holds:
 * IDs, codes and the names of changed fields, never personal data (A4).
 */
public enum AuditAction {
    /** Details: the roles. */
    USER_CREATED(AuditEntity.USER),
    /** Details: the names of the changed fields. */
    USER_UPDATED(AuditEntity.USER),
    /** Details: the roles before and after. */
    USER_ROLES_CHANGED(AuditEntity.USER),
    USER_ACTIVATED(AuditEntity.USER),
    USER_DEACTIVATED(AuditEntity.USER),
    /** A temporary password set by an administrator. */
    USER_PASSWORD_RESET(AuditEntity.USER),
    /** By the user themselves. */
    USER_PASSWORD_CHANGED(AuditEntity.USER),
    /** At startup, without an actor. */
    FIRST_ADMINISTRATOR_CREATED(AuditEntity.USER),

    CANDIDATE_CREATED(AuditEntity.CANDIDATE),
    /** Details: the names of the changed fields. */
    CANDIDATE_UPDATED(AuditEntity.CANDIDATE),
    /** Details: the candidate and the engineering role. */
    APPLICATION_ADDED(AuditEntity.CANDIDATE_APPLICATION),
    /** Details: the candidate and the names of the changed fields. */
    APPLICATION_UPDATED(AuditEntity.CANDIDATE_APPLICATION),
    /** Details: the candidate and the status before and after. */
    APPLICATION_STATUS_CHANGED(AuditEntity.CANDIDATE_APPLICATION),

    /** Details: the application, the template and the interviewers. */
    INTERVIEW_CREATED(AuditEntity.INTERVIEW),
    /** Details: the names of the changed fields. */
    INTERVIEW_UPDATED(AuditEntity.INTERVIEW),
    /** Details: the users added and removed. */
    INTERVIEWERS_CHANGED(AuditEntity.INTERVIEW),
    /** Details: the users added and removed. */
    HIRING_MANAGERS_CHANGED(AuditEntity.INTERVIEW),
    /** Details: the status before and after. */
    INTERVIEW_STATUS_CHANGED(AuditEntity.INTERVIEW),

    /** Details: the interview. */
    EVALUATION_SUBMITTED(AuditEntity.EVALUATION),

    /** Details: the decision; the reason stays in the decision. */
    HIRING_DECISION_RECORDED(AuditEntity.HIRING_DECISION),

    // Reads of expected answers and rubrics (Step 49)
    /** An interviewer opened the workspace, which shows the expected answers and rubrics (AUD-02). */
    INTERVIEW_WORKSPACE_VIEWED(AuditEntity.INTERVIEW),

    // The technical administrator's catalogue (Step 49)
    /** Details: the code. */
    SENIORITY_LEVEL_CREATED(AuditEntity.SENIORITY_LEVEL),
    /** Details: the names of the changed fields. */
    SENIORITY_LEVEL_UPDATED(AuditEntity.SENIORITY_LEVEL),
    /** Details: active before and after. */
    SENIORITY_LEVEL_STATUS_CHANGED(AuditEntity.SENIORITY_LEVEL),
    /** Details: the category. */
    COMPETENCY_CREATED(AuditEntity.COMPETENCY),
    /** Details: the names of the changed fields. */
    COMPETENCY_UPDATED(AuditEntity.COMPETENCY),
    /** Details: active before and after. */
    COMPETENCY_STATUS_CHANGED(AuditEntity.COMPETENCY),
    /** Details: the seniority level. */
    ENGINEERING_ROLE_CREATED(AuditEntity.ENGINEERING_ROLE),
    /** Details: the names of the changed fields. */
    ENGINEERING_ROLE_UPDATED(AuditEntity.ENGINEERING_ROLE),
    /** Details: active before and after. */
    ENGINEERING_ROLE_STATUS_CHANGED(AuditEntity.ENGINEERING_ROLE),
    /** Details: the competencies added, removed and changed, and whether they were reordered. */
    ROLE_COMPETENCIES_CHANGED(AuditEntity.ENGINEERING_ROLE),
    /** Details: the competency, the seniority levels, the type and the first version's number. */
    QUESTION_CREATED(AuditEntity.QUESTION),
    /** Details: the names of the changed fields. */
    QUESTION_UPDATED(AuditEntity.QUESTION),
    /** Details: the new version's number and ID; the content stays in the version. */
    QUESTION_VERSION_CREATED(AuditEntity.QUESTION),
    /** Details: the status before and after. */
    QUESTION_STATUS_CHANGED(AuditEntity.QUESTION),
    /** Details: the engineering role. */
    TEMPLATE_CREATED(AuditEntity.INTERVIEW_TEMPLATE),
    /** Details: the names of the changed fields. */
    TEMPLATE_UPDATED(AuditEntity.INTERVIEW_TEMPLATE),
    /** Details: the status before and after. */
    TEMPLATE_STATUS_CHANGED(AuditEntity.INTERVIEW_TEMPLATE),
    /** Details: the competencies added, removed and changed, and whether they were reordered. */
    TEMPLATE_COMPETENCIES_CHANGED(AuditEntity.INTERVIEW_TEMPLATE),
    /**
     * Details: the questions added, removed and changed (another version or duration), and whether they were
     * reordered.
     */
    TEMPLATE_QUESTIONS_CHANGED(AuditEntity.INTERVIEW_TEMPLATE);

    private final AuditEntity entity;

    AuditAction(AuditEntity entity) {
        this.entity = entity;
    }

    public AuditEntity entity() {
        return entity;
    }
}
