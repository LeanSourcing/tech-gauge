package com.lean.techgauge.interview;

import com.lean.techgauge.common.HrOnly;
import com.lean.techgauge.common.PageQuery;
import com.lean.techgauge.common.PageResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;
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
 * Interviews. HR only for now; assigned interviewers get their own access with the interviewer workspace, hiring
 * managers with reporting. No response contains question texts, expected answers or rubrics.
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

    /** The templates that can be used for the application: active, for its engineering role. */
    @GetMapping("/template-options")
    public List<TemplateOptionResponse> templateOptions(@RequestParam Long applicationId) {
        return service.templateOptions(applicationId);
    }

    @PostMapping
    public ResponseEntity<InterviewResponse> create(@Valid @RequestBody CreateInterviewRequest request) {
        InterviewResponse created = service.create(request);
        return ResponseEntity.created(URI.create(PATH + "/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    public InterviewResponse update(@PathVariable Long id, @Valid @RequestBody UpdateInterviewRequest request) {
        return service.update(id, request);
    }

    @PutMapping("/{id}/interviewers")
    public InterviewResponse replaceInterviewers(@PathVariable Long id,
            @Valid @RequestBody ReplaceInterviewersRequest request) {
        return service.replaceInterviewers(id, request);
    }

    @PatchMapping("/{id}/status")
    public InterviewResponse changeStatus(@PathVariable Long id,
            @Valid @RequestBody ChangeInterviewStatusRequest request) {
        return service.changeStatus(id, request);
    }
}
