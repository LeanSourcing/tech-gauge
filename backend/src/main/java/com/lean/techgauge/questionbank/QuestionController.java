package com.lean.techgauge.questionbank;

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
import org.springframework.web.bind.annotation.RestController;

/** The question bank. Questions include expected answers and rubrics, so every endpoint is for technical admins. */
@RestController
@RequestMapping(QuestionController.PATH)
@TechnicalAdminOnly
class QuestionController {

    static final String PATH = "/api/v1/questions";

    private final QuestionService service;

    QuestionController(QuestionService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<QuestionSummaryResponse> list(
            @ParameterObject QuestionFilter filter, @Valid @ParameterObject PageQuery pageQuery) {
        return service.list(filter, pageQuery);
    }

    @GetMapping("/{id}")
    public QuestionResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    public ResponseEntity<QuestionResponse> create(@Valid @RequestBody CreateQuestionRequest request,
            Authentication caller) {
        QuestionResponse created = service.create(request, CurrentUser.id(caller));
        return ResponseEntity.created(URI.create(PATH + "/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    public QuestionResponse update(@PathVariable Long id, @Valid @RequestBody UpdateQuestionRequest request,
            Authentication caller) {
        return service.update(id, request, CurrentUser.id(caller));
    }

    @PatchMapping("/{id}/status")
    public QuestionResponse changeStatus(
            @PathVariable Long id, @Valid @RequestBody ChangeQuestionStatusRequest request, Authentication caller) {
        return service.changeStatus(id, request, CurrentUser.id(caller));
    }

    @GetMapping("/{id}/versions")
    public PageResponse<QuestionVersionSummaryResponse> listVersions(
            @PathVariable Long id, @Valid @ParameterObject PageQuery pageQuery) {
        return service.listVersions(id, pageQuery);
    }

    @GetMapping("/{id}/versions/{versionId}")
    public QuestionVersionResponse getVersion(@PathVariable Long id, @PathVariable Long versionId) {
        return service.getVersion(id, versionId);
    }

    /** Returns the question with the new version as its current version. */
    @PostMapping("/{id}/versions")
    public ResponseEntity<QuestionResponse> createVersion(
            @PathVariable Long id, @Valid @RequestBody CreateQuestionVersionRequest request, Authentication caller) {
        QuestionResponse updated = service.createVersion(id, request, CurrentUser.id(caller));
        URI location = URI.create(PATH + "/" + id + "/versions/" + updated.currentVersion().id());
        return ResponseEntity.created(location).body(updated);
    }
}
