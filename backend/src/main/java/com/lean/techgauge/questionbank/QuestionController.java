package com.lean.techgauge.questionbank;

import com.lean.techgauge.common.PageQuery;
import com.lean.techgauge.common.PageResponse;
import com.lean.techgauge.security.TechnicalAdminOnly;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;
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
    public QuestionResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping
    public ResponseEntity<QuestionResponse> create(@Valid @RequestBody CreateQuestionRequest request) {
        QuestionResponse created = service.create(request);
        return ResponseEntity.created(URI.create(PATH + "/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    public QuestionResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateQuestionRequest request) {
        return service.update(id, request);
    }

    @PatchMapping("/{id}/status")
    public QuestionResponse changeStatus(
            @PathVariable UUID id, @Valid @RequestBody ChangeQuestionStatusRequest request) {
        return service.changeStatus(id, request);
    }

    @GetMapping("/{id}/versions")
    public PageResponse<QuestionVersionSummaryResponse> listVersions(
            @PathVariable UUID id, @Valid @ParameterObject PageQuery pageQuery) {
        return service.listVersions(id, pageQuery);
    }

    @GetMapping("/{id}/versions/{versionId}")
    public QuestionVersionResponse getVersion(@PathVariable UUID id, @PathVariable UUID versionId) {
        return service.getVersion(id, versionId);
    }

    /** Returns the question with the new version as its current version. */
    @PostMapping("/{id}/versions")
    public ResponseEntity<QuestionResponse> createVersion(
            @PathVariable UUID id, @Valid @RequestBody CreateQuestionVersionRequest request) {
        QuestionResponse updated = service.createVersion(id, request);
        URI location = URI.create(PATH + "/" + id + "/versions/" + updated.currentVersion().id());
        return ResponseEntity.created(location).body(updated);
    }
}
