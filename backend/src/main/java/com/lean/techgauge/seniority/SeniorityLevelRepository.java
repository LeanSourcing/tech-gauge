package com.lean.techgauge.seniority;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface SeniorityLevelRepository extends JpaRepository<SeniorityLevel, UUID> {

    boolean existsByCode(String code);

    @Query("""
            select s from SeniorityLevel s
            where (:active is null or s.active = :active)
              and lower(s.name) like lower(:namePattern) escape '!'
            """)
    Page<SeniorityLevel> search(
            @Param("active") Boolean active, @Param("namePattern") String namePattern, Pageable pageable);
}
