package com.lean.techgauge.user;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {

    /** Any change that could leave no active technical administrator takes this lock first. */
    long ADMINISTRATOR_CHANGE_LOCK = 5_001L;

    @Query("""
            select u from UserAccount u
            where (:role is null or :role member of u.roles)
              and (:active is null or u.active = :active)
              and (lower(concat(u.firstName, ' ', u.lastName)) like lower(:pattern) escape '!'
                   or u.email like lower(:pattern) escape '!')
            """)
    Page<UserAccount> search(
            @Param("role") ApplicationRole role,
            @Param("active") Boolean active,
            @Param("pattern") String pattern,
            Pageable pageable);

    boolean existsByEmail(String email);

    @EntityGraph(attributePaths = "roles")
    Optional<UserAccount> findWithRolesById(UUID id);

    @EntityGraph(attributePaths = "roles")
    Optional<UserAccount> findWithRolesByEmail(String email);

    /**
     * Counts a failed login in one statement, so that concurrent attempts are all counted. The attempt that reaches
     * the limit locks the account and starts a new count. Does not change the version, so that failed logins never
     * conflict with administrators' edits.
     */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            update app_user set
                failed_login_attempts = case when failed_login_attempts + 1 >= :maxAttempts then 0
                                             else failed_login_attempts + 1 end,
                locked_until = case when failed_login_attempts + 1 >= :maxAttempts
                                    then now() + make_interval(mins => :lockMinutes) else locked_until end
            where id = :id
            """, nativeQuery = true)
    int recordFailedLogin(@Param("id") UUID id, @Param("maxAttempts") int maxAttempts,
            @Param("lockMinutes") int lockMinutes);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            update app_user set failed_login_attempts = 0, locked_until = null
            where id = :id and (failed_login_attempts > 0 or locked_until is not null)
            """, nativeQuery = true)
    int clearFailedLogins(@Param("id") UUID id);

    boolean existsByEmailAndIdNot(String email, UUID id);

    @Query("select count(u) from UserAccount u where u.active = true and :role member of u.roles")
    long countActiveWithRole(@Param("role") ApplicationRole role);

    /**
     * Serializes the changes that could remove the last active technical administrator until the transaction ends.
     * Queries after it see the changes committed by the transaction that held the lock before.
     */
    @Query(value = "select 1 from pg_advisory_xact_lock(:key)", nativeQuery = true)
    int lockAdministratorChanges(@Param("key") long key);
}
