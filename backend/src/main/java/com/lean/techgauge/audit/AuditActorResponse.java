package com.lean.techgauge.audit;

record AuditActorResponse(Long id, String firstName, String lastName) {

    static AuditActorResponse from(AuditActor actor) {
        return new AuditActorResponse(actor.id(), actor.firstName(), actor.lastName());
    }
}
