package com.lean.techgauge.competency;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface CompetencyRepository extends JpaRepository<Competency, UUID> {

    @Query("""
            select c from Competency c
            where (:active is null or c.active = :active)
              and (:category is null or c.category = :category)
              and lower(c.name) like lower(:namePattern) escape '!'
            """)
    Page<Competency> search(
            @Param("active") Boolean active,
            @Param("category") CompetencyCategory category,
            @Param("namePattern") String namePattern,
            Pageable pageable);

    /** Uses the same case-insensitive comparison as the database's unique index on active names. */
    @Query("""
            select count(c) > 0 from Competency c
            where c.active = true
              and lower(c.name) = lower(:name)
            """)
    boolean existsActiveWithName(@Param("name") String name);

    /** Like {@link #existsActiveWithName}, ignoring the competency being changed. */
    @Query("""
            select count(c) > 0 from Competency c
            where c.active = true
              and lower(c.name) = lower(:name)
              and c.id <> :excludedId
            """)
    boolean existsOtherActiveWithName(@Param("name") String name, @Param("excludedId") UUID excludedId);
}
