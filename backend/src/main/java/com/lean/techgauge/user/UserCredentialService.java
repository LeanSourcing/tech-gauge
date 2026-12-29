package com.lean.techgauge.user;

import com.lean.techgauge.audit.AuditAction;
import com.lean.techgauge.audit.AuditTrail;
import com.lean.techgauge.common.InvalidFieldException;
import com.lean.techgauge.common.TextRules;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Login checks and password changes.
 *
 * <p>Every rejected login takes about as long as a successful one, because a password is always compared: against
 * a fixed hash when the email is unknown. This keeps response times from revealing which emails exist.
 *
 * <p>Password hashing is slow on purpose, so it runs outside any database transaction: a flood of login attempts
 * must not hold database connections. The account is read first, and each write is a single short statement or
 * an optimistically locked save. A password change is saved with its audit entry in one short transaction (AUD A3).
 */
@Service
class UserCredentialService implements UserCredentials, UserAccountLookup {

    private static final Logger log = LoggerFactory.getLogger(UserCredentialService.class);

    private final UserAccountRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final String unknownUserHash;
    private final AuditTrail audit;
    private final TransactionTemplate transaction;

    UserCredentialService(UserAccountRepository repository, PasswordEncoder passwordEncoder, AuditTrail audit,
            TransactionTemplate transaction) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
        this.transaction = transaction;
        this.unknownUserHash = passwordEncoder.encode("not the password of any user");
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserAccountReference> find(Long id) {
        return repository.findWithRolesById(id).map(UserAccountReference::from);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, UserAccountReference> findAll(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return repository.findWithRolesByIdIn(Set.copyOf(ids)).stream()
                .collect(Collectors.toUnmodifiableMap(UserAccount::getId, UserAccountReference::from));
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserAccountReference> findActiveWithRole(ApplicationRole role) {
        return repository.findActiveWithRole(role).stream().map(UserAccountReference::from).toList();
    }

    @Override
    public Optional<UserAccountReference> authenticate(String email, String password) {
        // No stored email contains a control character, and PostgreSQL rejects NUL: treat it as an unknown email
        // without a query, so the response, the log and the timing are those of any other failed login.
        String stripped = email.strip();
        Optional<UserAccount> found = TextRules.containsInvalidSearchCharacter(stripped) ? Optional.empty()
                : repository.findWithRolesByEmail(UserService.normalizeEmail(stripped));
        boolean matches = matches(password, found.map(UserAccount::getPasswordHash).orElse(unknownUserHash));
        if (found.isEmpty()) {
            log.info("Failed login for unknown email");
            return Optional.empty();
        }
        UserAccount user = found.get();
        if (user.isLocked(Instant.now())) {
            log.info("Failed login for user {}: account locked", user.getId());
            return Optional.empty();
        }
        if (!matches) {
            recordFailure(user);
            return Optional.empty();
        }
        if (!user.isActive()) {
            log.info("Failed login for user {}: account deactivated", user.getId());
            return Optional.empty();
        }
        UserAccountReference reference = UserAccountReference.from(user);
        repository.clearFailedLogins(user.getId());
        log.info("User {} logged in", user.getId());
        return Optional.of(reference);
    }

    /** A wrong current password is counted, so a stolen access token cannot be used to guess the password. */
    @Override
    public UserAccountReference changePassword(Long userId, String currentPassword, String newPassword) {
        UserAccount user = repository.findWithRolesById(userId)
                .orElseThrow(() -> new IllegalStateException("Missing user " + userId));
        if (user.isLocked(Instant.now()) || !matches(currentPassword, user.getPasswordHash())) {
            if (!user.isLocked(Instant.now())) {
                recordFailure(user);
            }
            throw new InvalidFieldException("currentPassword", "is not correct");
        }
        UserService.requireValidPassword("newPassword", newPassword, user.getEmail());
        if (matches(newPassword, user.getPasswordHash())) {
            throw new InvalidFieldException("newPassword", "must differ from the current password");
        }
        user.changePassword(passwordEncoder.encode(newPassword));
        // A concurrent change to the account (for example a second password change) fails with a version conflict
        UserAccount saved = transaction.execute(status -> {
            UserAccount changed = repository.saveAndFlush(user);
            audit.record(userId, AuditAction.USER_PASSWORD_CHANGED, userId);
            return changed;
        });
        log.info("User {} changed their password", userId);
        return UserAccountReference.from(saved);
    }

    private void recordFailure(UserAccount user) {
        repository.recordFailedLogin(user.getId(), UserRules.MAX_FAILED_LOGINS, UserRules.LOCK_MINUTES);
        log.info("Failed login for user {}: wrong password", user.getId());
    }

    /** BCrypt cannot check longer passwords; no stored password is longer. */
    private boolean matches(String password, String hash) {
        if (password.getBytes(StandardCharsets.UTF_8).length > UserRules.PASSWORD_MAX_BYTES) {
            passwordEncoder.matches("", unknownUserHash);
            return false;
        }
        return passwordEncoder.matches(password, hash);
    }
}
