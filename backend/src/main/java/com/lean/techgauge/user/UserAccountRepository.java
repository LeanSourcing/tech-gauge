package com.lean.techgauge.user;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
