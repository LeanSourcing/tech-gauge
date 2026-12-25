package com.lean.techgauge.seniority;

import com.lean.techgauge.common.ChangeStatusRequest;
import com.lean.techgauge.common.CurrentUser;
import com.lean.techgauge.common.PageQuery;
import com.lean.techgauge.common.PageResponse;
import com.lean.techgauge.common.AnyApplicationRole;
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

@RestController
@RequestMapping(SeniorityLevelController.PATH)
class SeniorityLevelController {

    static final String PATH = "/api/v1/seniority-levels";

    private final SeniorityLevelService service;

    SeniorityLevelController(SeniorityLevelService service) {
        this.service = service;
    }

    @GetMapping
    @AnyApplicationRole
    public PageResponse<SeniorityLevelResponse> list(
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) String search,
            @Valid @ParameterObject PageQuery pageQuery) {
        return service.list(active, search, pageQuery);
    }

    @GetMapping("/{id}")
    @AnyApplicationRole
    public SeniorityLevelResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @TechnicalAdminOnly
    public ResponseEntity<SeniorityLevelResponse> create(@Valid @RequestBody CreateSeniorityLevelRequest request,
            Authentication caller) {
        SeniorityLevelResponse created = service.create(request, CurrentUser.id(caller));
        return ResponseEntity.created(URI.create(PATH + "/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @TechnicalAdminOnly
    public SeniorityLevelResponse update(
            @PathVariable Long id, @Valid @RequestBody UpdateSeniorityLevelRequest request, Authentication caller) {
        return service.update(id, request, CurrentUser.id(caller));
    }

    @PatchMapping("/{id}/status")
    @TechnicalAdminOnly
    public SeniorityLevelResponse changeStatus(
            @PathVariable Long id, @Valid @RequestBody ChangeStatusRequest request, Authentication caller) {
        return service.changeStatus(id, request, CurrentUser.id(caller));
    }
}
