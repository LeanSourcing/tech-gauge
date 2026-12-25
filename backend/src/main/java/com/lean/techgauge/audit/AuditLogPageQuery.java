package com.lean.techgauge.audit;

import com.lean.techgauge.common.PageQuery;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Sort;

/**
 * The paging of the audit log (AUD N3): as {@link PageQuery}, but newest first when no direction is given, since the
 * latest entries are looked for first.
 */
record AuditLogPageQuery(
        @Min(0) @Max(100_000) Integer page,
        @Min(1) @Max(100) Integer size,
        String sort,
        Sort.Direction direction) {

    PageQuery toPageQuery() {
        return new PageQuery(page, size, sort, direction == null ? Sort.Direction.DESC : direction);
    }
}
