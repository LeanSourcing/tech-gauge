package com.lean.techgauge.template;

import com.lean.techgauge.common.CurrentUser;
import com.lean.techgauge.common.PageQuery;
import com.lean.techgauge.common.PageResponse;
import com.lean.techgauge.common.TechnicalAdminOnly;
import jakarta.validation.Valid;
import java.net.URI;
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
 * Interview templates. Technical administrators only for now; HR gets read access to active templates with the
 * interviews chapter, its first use.
 */
@RestController
@RequestMapping(InterviewTemplateController.PATH)
@TechnicalAdminOnly
class InterviewTemplateController {

    static final String PATH = "/api/v1/interview-templates";

    private final InterviewTemplateService service;

    InterviewTemplateController(InterviewTemplateService service) {
        this.service = service;
    }

    /** {@code seniorityLevelId} filters by the seniority level of the template's role. */
    @GetMapping
    public PageResponse<InterviewTemplateSummaryResponse> list(
            @RequestParam(required = false) Long engineeringRoleId,
            @RequestParam(required = false) Long seniorityLevelId,
            @RequestParam(required = false) TemplateStatus status,
            @RequestParam(required = false) String search,
            @Valid @ParameterObject PageQuery pageQuery) {
        return service.list(engineeringRoleId, seniorityLevelId, status, search, pageQuery);
    }

    @GetMapping("/{id}")
    public InterviewTemplateResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    public ResponseEntity<InterviewTemplateResponse> create(
            @Valid @RequestBody CreateInterviewTemplateRequest request, Authentication caller) {
        InterviewTemplateResponse created = service.create(request, CurrentUser.id(caller));
        return ResponseEntity.created(URI.create(PATH + "/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    public InterviewTemplateResponse update(
            @PathVariable Long id, @Valid @RequestBody UpdateInterviewTemplateRequest request, Authentication caller) {
        return service.update(id, request, CurrentUser.id(caller));
    }

    @PatchMapping("/{id}/status")
    public InterviewTemplateResponse changeStatus(
            @PathVariable Long id, @Valid @RequestBody ChangeTemplateStatusRequest request, Authentication caller) {
        return service.changeStatus(id, request, CurrentUser.id(caller));
    }

    @PutMapping("/{id}/competencies")
    public InterviewTemplateResponse replaceCompetencies(
            @PathVariable Long id, @Valid @RequestBody ReplaceTemplateCompetenciesRequest request,
            Authentication caller) {
        return service.replaceCompetencies(id, request, CurrentUser.id(caller));
    }

    @PutMapping("/{id}/questions")
    public InterviewTemplateResponse replaceQuestions(
            @PathVariable Long id, @Valid @RequestBody ReplaceTemplateQuestionsRequest request,
            Authentication caller) {
        return service.replaceQuestions(id, request, CurrentUser.id(caller));
    }
}
