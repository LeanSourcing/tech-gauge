package com.lean.techgauge.reporting;

import com.lean.techgauge.common.CurrentUser;
import com.lean.techgauge.common.HiringManagerOnly;
import com.lean.techgauge.common.HrOrHiringManager;
import com.lean.techgauge.common.PageResponse;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class ReportController {

    private static final String HR_AUTHORITY = "ROLE_HR";

    private final ReportService service;

    ReportController(ReportService service) {
        this.service = service;
    }

    /**
     * The report of a completed interview: HR for any interview, a hiring manager for the interviews they are assigned
     * to; not found for anyone else.
     */
    @GetMapping("/interviews/{id}/report")
    @HrOrHiringManager
    public InterviewReportResponse report(@PathVariable Long id, Authentication caller) {
        boolean hr = caller.getAuthorities().stream()
                .anyMatch(authority -> HR_AUTHORITY.equals(authority.getAuthority()));
        return service.report(id, CurrentUser.id(caller), hr);
    }

    /** The caller's reports: the completed interviews they are assigned to as a hiring manager, newest first. */
    @GetMapping("/reports")
    @HiringManagerOnly
    public PageResponse<ReportSummaryResponse> reports(
            @Valid @ParameterObject ReportPageQuery pageQuery,
            Authentication caller) {
        return service.reportsOf(CurrentUser.id(caller), pageQuery.toPageQuery());
    }
}
