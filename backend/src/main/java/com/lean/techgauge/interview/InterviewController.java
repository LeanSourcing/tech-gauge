package com.lean.techgauge.interview;

import com.lean.techgauge.common.CurrentUser;
import com.lean.techgauge.common.HrOnly;
import com.lean.techgauge.common.PageQuery;
import com.lean.techgauge.common.PageResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Interviews, for HR. Assigned interviewers use {@link InterviewerWorkspaceController}. HR assigns hiring managers
 * here; they read only the reports of their interviews, in the reporting module. No response contains question texts, expected answers or rubrics.
 */
@RestController
@RequestMapping(InterviewController.PATH)
@HrOnly
class InterviewController {

    static final String PATH = "/api/v1/interviews";

    private final InterviewService service;

    InterviewController(InterviewService service) {
        this.service = service;
    }

    /**
     * {@code from} (inclusive) and {@code to} (exclusive) filter by the scheduled time, as instants with a time zone
     * offset; with either, interviews without a time are left out. Sorted by time by default; interviews without a
     * time come last in both directions.
     */
    @GetMapping
    public PageResponse<InterviewSummaryResponse> list(
            @RequestParam(required = false) InterviewStatus status,
            @RequestParam(required = false) Long candidateId,
            @RequestParam(required = false) Long interviewerUserId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @Valid @ParameterObject PageQuery pageQuery) {
        return service.list(status, candidateId, interviewerUserId, from, to, pageQuery);
    }

    @GetMapping("/{id}")
    public InterviewResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    /** The users who can be assigned: active, with the INTERVIEWER role. */
    @GetMapping("/interviewer-options")
    public List<InterviewerOptionResponse> interviewerOptions() {
        return service.interviewerOptions();
    }

    /** The users who can be assigned to read the report: active, with the HIRING_MANAGER role. */
    @GetMapping("/hiring-manager-options")
    public List<HiringManagerOptionResponse> hiringManagerOptions() {
        return service.hiringManagerOptions();
    }

    /** The templates that can be used for the application: active, for its engineering role. */
    @GetMapping("/template-options")
    public List<TemplateOptionResponse> templateOptions(@RequestParam Long applicationId) {
        return service.templateOptions(applicationId);
    }

    @PostMapping
    public ResponseEntity<InterviewResponse> create(@Valid @RequestBody CreateInterviewRequest request,
            Authentication caller) {
        InterviewResponse created = service.create(request, CurrentUser.id(caller));
        return ResponseEntity.created(URI.create(PATH + "/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    public InterviewResponse update(@PathVariable Long id, @Valid @RequestBody UpdateInterviewRequest request,
            Authentication caller) {
        return service.update(id, request, CurrentUser.id(caller));
    }

    @PutMapping("/{id}/interviewers")
    public InterviewResponse replaceInterviewers(@PathVariable Long id,
            @Valid @RequestBody ReplaceInterviewersRequest request, Authentication caller) {
        return service.replaceInterviewers(id, request, CurrentUser.id(caller));
    }

    /** In any status but cancelled (RPT P4). */
    @PutMapping("/{id}/hiring-managers")
    public InterviewResponse replaceHiringManagers(@PathVariable Long id,
            @Valid @RequestBody ReplaceHiringManagersRequest request, Authentication caller) {
        return service.replaceHiringManagers(id, request, CurrentUser.id(caller));
    }

    @PatchMapping("/{id}/status")
    public InterviewResponse changeStatus(@PathVariable Long id,
            @Valid @RequestBody ChangeInterviewStatusRequest request, Authentication caller) {
        return service.changeStatus(id, request, CurrentUser.id(caller));
    }
}
