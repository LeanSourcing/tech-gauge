package com.lean.techgauge.user;

import com.lean.techgauge.audit.AuditAction;
import com.lean.techgauge.audit.AuditDetails;
import com.lean.techgauge.audit.AuditTrail;
import com.lean.techgauge.common.ChangeStatusRequest;
import com.lean.techgauge.common.ConflictException;
import com.lean.techgauge.common.EmailRules;
import com.lean.techgauge.common.InvalidFieldException;
import com.lean.techgauge.common.PageQuery;
import com.lean.techgauge.common.PageResponse;
import com.lean.techgauge.common.ResourceNotFoundException;
import com.lean.techgauge.common.SearchPattern;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * User accounts and their application roles.
 *
 * <p>Rules: emails are unique and stored in lowercase. Every user has at least one role. Passwords set by an
 * administrator are temporary. At least one active technical administrator always remains, and administrators
 * cannot deactivate themselves or remove their own administrator role. Every change is audited (AUD A6); an update
 * that changes nothing is not.
 */
@Service
@Transactional(readOnly = true)
class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private static final String DEFAULT_SORT = "lastName";
    private static final Set<String> SORTABLE_FIELDS = Set.of(DEFAULT_SORT, "email", "createdAt");

    private final UserAccountRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final AuditTrail audit;

    UserService(UserAccountRepository repository, PasswordEncoder passwordEncoder, AuditTrail audit) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
    }

    public PageResponse<UserResponse> list(UserFilter filter, PageQuery pageQuery) {
        Instant now = Instant.now();
        return PageResponse.from(repository.search(filter.role(), filter.active(),
                        SearchPattern.contains(filter.search()), pageQuery.toPageable(SORTABLE_FIELDS, DEFAULT_SORT))
                .map(user -> UserResponse.from(user, now)));
    }

    public boolean hasActiveAdministrator() {
        return repository.countActiveWithRole(ApplicationRole.TECHNICAL_ADMIN) > 0;
    }

    public UserResponse get(Long id) {
        return UserResponse.from(find(id), Instant.now());
    }

    @Transactional
    public UserResponse create(CreateUserRequest request, Long actorId) {
        String email = normalizeEmail(request.email());
        requireValidPassword("temporaryPassword", request.temporaryPassword(), email);
        if (repository.existsByEmail(email)) {
            throw duplicateEmail(email);
        }
        UserAccount user = save(new UserAccount(email, request.firstName().strip(), request.lastName().strip(),
                request.roles(), passwordEncoder.encode(request.temporaryPassword())));
        audit.record(actorId, AuditAction.USER_CREATED, user.getId(),
                AuditDetails.create().withAll("roles", user.getRoles()));
        log.info("User {} created with roles {} by {}", user.getId(), user.getRoles(), actorId);
        return UserResponse.from(user, Instant.now());
    }

    @Transactional
    public UserResponse update(Long id, UpdateUserRequest request, Long actorId) {
        UserAccount user = findForUpdate(id, request.version());
        String email = normalizeEmail(request.email());
        if (repository.existsByEmailAndIdNot(email, id)) {
            throw duplicateEmail(email);
        }
        String firstName = request.firstName().strip();
        String lastName = request.lastName().strip();
        AuditDetails changes = AuditDetails.create()
                .compare("email", user.getEmail(), email)
                .compare("firstName", user.getFirstName(), firstName)
                .compare("lastName", user.getLastName(), lastName);
        user.update(email, firstName, lastName);
        UserAccount saved = save(user);
        if (changes.hasChanges()) {
            audit.record(actorId, AuditAction.USER_UPDATED, id, changes);
        }
        log.info("User {} updated by {}", id, actorId);
        return UserResponse.from(saved, Instant.now());
    }

    @Transactional
    public UserResponse replaceRoles(Long id, ReplaceUserRolesRequest request, Long actorId) {
        repository.lockAdministratorChanges(UserAccountRepository.ADMINISTRATOR_CHANGE_LOCK);
        UserAccount user = findForUpdate(id, request.version());
        if (user.hasRole(ApplicationRole.TECHNICAL_ADMIN) && !request.roles().contains(ApplicationRole.TECHNICAL_ADMIN)) {
            if (id.equals(actorId)) {
                throw new ConflictException("You cannot remove your own technical administrator role.");
            }
            if (user.isActive()) {
                requireAnotherActiveAdministrator();
            }
        }
        Set<ApplicationRole> before = Set.copyOf(user.getRoles());
        user.replaceRoles(request.roles());
        UserAccount saved = save(user);
        if (!before.equals(saved.getRoles())) {
            audit.record(actorId, AuditAction.USER_ROLES_CHANGED, id,
                    AuditDetails.create().fromTo(before, saved.getRoles()));
        }
        log.info("Roles of user {} set to {} by {}", id, saved.getRoles(), actorId);
        return UserResponse.from(saved, Instant.now());
    }

    /** Setting the current status again succeeds without changing the user. */
    @Transactional
    public UserResponse changeStatus(Long id, ChangeStatusRequest request, Long actorId) {
        repository.lockAdministratorChanges(UserAccountRepository.ADMINISTRATOR_CHANGE_LOCK);
        UserAccount user = findForUpdate(id, request.version());
        if (user.isActive() == request.active()) {
            return UserResponse.from(user, Instant.now());
        }
        if (!request.active()) {
            if (id.equals(actorId)) {
                throw new ConflictException("You cannot deactivate your own account.");
            }
            if (user.hasRole(ApplicationRole.TECHNICAL_ADMIN)) {
                requireAnotherActiveAdministrator();
            }
        }
        user.setActive(request.active());
        UserAccount saved = save(user);
        audit.record(actorId, saved.isActive() ? AuditAction.USER_ACTIVATED : AuditAction.USER_DEACTIVATED, id);
        log.info("User {} {} by {}", id, saved.isActive() ? "activated" : "deactivated", actorId);
        return UserResponse.from(saved, Instant.now());
    }

    /** Sets a temporary password and ends a lockout. */
    @Transactional
    public UserResponse resetPassword(Long id, ResetPasswordRequest request, Long actorId) {
        UserAccount user = findForUpdate(id, request.version());
        requireValidPassword("temporaryPassword", request.temporaryPassword(), user.getEmail());
        user.setTemporaryPassword(passwordEncoder.encode(request.temporaryPassword()));
        UserResponse response = UserResponse.from(save(user), Instant.now());
        audit.record(actorId, AuditAction.USER_PASSWORD_RESET, id);
        // Also clears failed logins counted after the account was loaded; ends this persistence context
        repository.clearFailedLogins(id);
        log.info("Password of user {} reset by {}", id, actorId);
        return response;
    }

    /**
     * Checks a change that removes one active technical administrator. Called with the administrator lock held, so
     * that two concurrent changes cannot both pass.
     */
    private void requireAnotherActiveAdministrator() {
        if (repository.countActiveWithRole(ApplicationRole.TECHNICAL_ADMIN) <= 1) {
            throw new ConflictException("At least one active technical administrator must remain.");
        }
    }

    /**
     * Creates the first technical administrator if there is no active one. Takes the administrator lock, so that
     * backends starting at the same time create at most one.
     *
     * @return whether the account was created
     */
    @Transactional
    public boolean createFirstAdministrator(String email, String password, String firstName, String lastName) {
        repository.lockAdministratorChanges(UserAccountRepository.ADMINISTRATOR_CHANGE_LOCK);
        if (repository.countActiveWithRole(ApplicationRole.TECHNICAL_ADMIN) > 0) {
            return false;
        }
        String normalized = normalizeEmail(email.strip());
        if (repository.existsByEmail(normalized)) {
            throw new IllegalStateException("No active technical administrator exists, and TECHGAUGE_ADMIN_EMAIL "
                    + "belongs to an existing user, which is never taken over. Set TECHGAUGE_ADMIN_EMAIL to an unused "
                    + "address, or reactivate an administrator in the database (see .env.example).");
        }
        requireValidPassword("password", password, normalized);
        UserAccount user = save(new UserAccount(normalized, firstName, lastName,
                Set.of(ApplicationRole.TECHNICAL_ADMIN), passwordEncoder.encode(password)));
        audit.record(null, AuditAction.FIRST_ADMINISTRATOR_CREATED, user.getId());
        log.info("First technical administrator {} created", user.getId());
        return true;
    }

    /** Lengths are checked by Bean Validation; this adds the rules that need the email or the encoded size. */
    static void requireValidPassword(String field, String password, String email) {
        if (password.isBlank()) {
            throw new InvalidFieldException(field, "must contain visible characters");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > UserRules.PASSWORD_MAX_BYTES) {
            throw new InvalidFieldException(field,
                    "must not be longer than %d bytes in UTF-8".formatted(UserRules.PASSWORD_MAX_BYTES));
        }
        if (password.strip().equalsIgnoreCase(email)) {
            throw new InvalidFieldException(field, "must not be the email address");
        }
    }

    static String normalizeEmail(String email) {
        return EmailRules.normalize(email);
    }

    private UserAccount find(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("User", id));
    }

    /** Rejects edits based on outdated data; changes made after this check are caught by the entity's version. */
    private UserAccount findForUpdate(Long id, Long expectedVersion) {
        UserAccount user = find(id);
        if (!user.getVersion().equals(expectedVersion)) {
            throw ConflictException.staleVersion();
        }
        return user;
    }

    /** Flushes so that the response contains the new version. */
    private UserAccount save(UserAccount user) {
        return repository.saveAndFlush(user);
    }

    private static ConflictException duplicateEmail(String email) {
        return new ConflictException("A user with the email %s already exists.".formatted(email));
    }
}
