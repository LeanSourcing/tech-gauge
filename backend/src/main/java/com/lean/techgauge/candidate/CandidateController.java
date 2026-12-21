package com.lean.techgauge.candidate;

import com.lean.techgauge.common.HrOnly;
import com.lean.techgauge.common.PageQuery;
import com.lean.techgauge.common.PageResponse;
import jakarta.validation.Valid;
import java.net.URI;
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
 * Candidates and their applications. HR only for now; hiring managers and interviewers get access limited to their
 * interviews with the interview and reporting chapters.
 */
@RestController
@RequestMapping(CandidateController.PATH)
@HrOnly
class CandidateController {

    static final String PATH = "/api/v1/candidates";

    private final CandidateService service;

    CandidateController(CandidateService service) {
        this.service = service;
    }

    /**
     * {@code search} matches the name or email. With {@code engineeringRoleId} or {@code applicationStatus}, only
     * candidates with an application that matches both.
     */
    @GetMapping
    public PageResponse<CandidateSummaryResponse> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long engineeringRoleId,
            @RequestParam(required = false) ApplicationStatus applicationStatus,
            @Valid @ParameterObject PageQuery pageQuery) {
        return service.list(search, engineeringRoleId, applicationStatus, pageQuery);
    }

    @GetMapping("/{id}")
    public CandidateResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    public ResponseEntity<CandidateResponse> create(@Valid @RequestBody CreateCandidateRequest request) {
        CandidateResponse created = service.create(request);
        return ResponseEntity.created(URI.create(PATH + "/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    public CandidateResponse update(@PathVariable Long id, @Valid @RequestBody UpdateCandidateRequest request) {
        return service.update(id, request);
    }

    /** Returns the whole candidate, whose version also covers its applications. */
    @PostMapping("/{id}/applications")
    public CandidateResponse addApplication(@PathVariable Long id,
            @Valid @RequestBody AddApplicationRequest request) {
        return service.addApplication(id, request);
    }

    @PutMapping("/{id}/applications/{applicationId}")
    public CandidateResponse updateApplication(@PathVariable Long id, @PathVariable Long applicationId,
            @Valid @RequestBody UpdateApplicationRequest request) {
        return service.updateApplication(id, applicationId, request);
    }

    @PatchMapping("/{id}/applications/{applicationId}/status")
    public CandidateResponse changeApplicationStatus(@PathVariable Long id, @PathVariable Long applicationId,
            @Valid @RequestBody ChangeApplicationStatusRequest request) {
        return service.changeApplicationStatus(id, applicationId, request);
    }
}
