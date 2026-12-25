package com.lean.techgauge.audit;

/** The user who made an audited change, as the audit log shows them: no email or other contact data (AUD N4). */
public record AuditActor(Long id, String firstName, String lastName) {
}
