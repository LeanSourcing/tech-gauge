package com.lean.techgauge.reporting;

import com.lean.techgauge.common.CurrentUser;
import com.lean.techgauge.common.HiringManagerOnly;
import com.lean.techgauge.common.HrOrHiringManager;
import com.lean.techgauge.common.PageResponse;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class ReportController {

    private static final String HR_AUTHORITY = "ROLE_HR";
    private static final String HIRING_MANAGER_AUTHORITY = "ROLE_HIRING_MANAGER";

    private final ReportService service;
    private final HiringDecisionService decisions;

    ReportController(ReportService service, HiringDecisionService decisions) {
        this.service = service;
        this.decisions = decisions;
    }

    /**
     * The report of a completed interview: HR for any interview, a hiring manager for the interviews they are assigned
     * to; not found for anyone else.
     */
    @GetMapping("/interviews/{id}/report")
    @HrOrHiringManager
    public InterviewReportResponse report(@PathVariable Long id, Authentication caller) {
        return service.report(id, CurrentUser.id(caller), has(caller, HR_AUTHORITY),
                has(caller, HIRING_MANAGER_AUTHORITY));
    }

    /**
     * Records the final human hiring decision of a completed interview (RPT H1-H7): one of its hiring managers, once;
     * the decision cannot be changed. Read it in the report.
     */
    @PostMapping("/interviews/{id}/hiring-decision")
    @ResponseStatus(HttpStatus.CREATED)
    @HiringManagerOnly
    public HiringDecisionResponse recordDecision(@PathVariable Long id,
            @Valid @RequestBody RecordHiringDecisionRequest request, Authentication caller) {
        return decisions.record(id, CurrentUser.id(caller), request);
    }

    /** The caller's reports: the completed interviews they are assigned to as a hiring manager, newest first. */
    @GetMapping("/reports")
    @HiringManagerOnly
    public PageResponse<ReportSummaryResponse> reports(
            @Valid @ParameterObject ReportPageQuery pageQuery,
            Authentication caller) {
        return service.reportsOf(CurrentUser.id(caller), pageQuery.toPageQuery());
    }

    private static boolean has(Authentication caller, String role) {
        return caller.getAuthorities().stream().anyMatch(authority -> role.equals(authority.getAuthority()));
    }
}
