package com.lean.techgauge.user;

import com.lean.techgauge.audit.AuditActor;
import com.lean.techgauge.audit.AuditActors;
import java.util.Collection;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Names the actors of audit entries for the audit log (AUD N5): the name only, deactivated users included. */
@Component
class UserAuditActors implements AuditActors {

    private final UserAccountRepository repository;

    UserAuditActors(UserAccountRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, AuditActor> findAll(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return repository.findAllById(ids).stream()
                .map(user -> new AuditActor(user.getId(), user.getFirstName(), user.getLastName()))
                .collect(Collectors.toUnmodifiableMap(AuditActor::id, Function.identity()));
    }
}
