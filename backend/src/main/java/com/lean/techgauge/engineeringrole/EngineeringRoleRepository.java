package com.lean.techgauge.engineeringrole;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface EngineeringRoleRepository extends JpaRepository<EngineeringRole, Long> {

    @Query("""
            select r from EngineeringRole r
            where (:active is null or r.active = :active)
              and (:seniorityLevelId is null or r.seniorityLevelId = :seniorityLevelId)
              and lower(r.name) like lower(:namePattern) escape '!'
            """)
    Page<EngineeringRole> search(
            @Param("active") Boolean active,
            @Param("seniorityLevelId") Long seniorityLevelId,
            @Param("namePattern") String namePattern,
            Pageable pageable);

    /** Uses the same case-insensitive comparison as the database's unique index on active names. */
    @Query("""
            select count(r) > 0 from EngineeringRole r
            where r.active = true
              and lower(r.name) = lower(:name)
              and r.id <> :excludedId
            """)
    boolean existsOtherActiveWithName(@Param("name") String name, @Param("excludedId") Long excludedId);

    @Query("select r.id from EngineeringRole r where r.seniorityLevelId = :seniorityLevelId")
    List<Long> findIdsBySeniorityLevelId(@Param("seniorityLevelId") Long seniorityLevelId);
}
