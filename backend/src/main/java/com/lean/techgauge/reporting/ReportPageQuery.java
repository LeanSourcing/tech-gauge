package com.lean.techgauge.reporting;

import com.lean.techgauge.common.PageQuery;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Sort;

/**
 * The paging of a hiring manager's reports: as {@link PageQuery}, but newest first when no direction is given, since
 * a hiring manager looks for the latest reports.
 */
record ReportPageQuery(
        @Min(0) @Max(100_000) Integer page,
        @Min(1) @Max(100) Integer size,
        String sort,
        Sort.Direction direction) {

    PageQuery toPageQuery() {
        return new PageQuery(page, size, sort, direction == null ? Sort.Direction.DESC : direction);
    }
}
