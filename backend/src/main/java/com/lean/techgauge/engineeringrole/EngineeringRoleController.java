package com.lean.techgauge.engineeringrole;

import com.lean.techgauge.common.ChangeStatusRequest;
import com.lean.techgauge.common.PageQuery;
import com.lean.techgauge.common.PageResponse;
import com.lean.techgauge.security.AnyApplicationRole;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(EngineeringRoleController.PATH)
class EngineeringRoleController {

    static final String PATH = "/api/v1/engineering-roles";

    private final EngineeringRoleService service;

    EngineeringRoleController(EngineeringRoleService service) {
        this.service = service;
    }

    @GetMapping
    @AnyApplicationRole
    public PageResponse<EngineeringRoleSummaryResponse> list(
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) UUID seniorityLevelId,
            @RequestParam(required = false) String search,
            @Valid @ParameterObject PageQuery pageQuery) {
        return service.list(active, seniorityLevelId, search, pageQuery);
    }

    @GetMapping("/{id}")
    @AnyApplicationRole
    public EngineeringRoleResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping
    @TechnicalAdminOnly
    public ResponseEntity<EngineeringRoleResponse> create(@Valid @RequestBody CreateEngineeringRoleRequest request) {
        EngineeringRoleResponse created = service.create(request);
        return ResponseEntity.created(URI.create(PATH + "/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @TechnicalAdminOnly
    public EngineeringRoleResponse update(
            @PathVariable UUID id, @Valid @RequestBody UpdateEngineeringRoleRequest request) {
        return service.update(id, request);
    }

    @PatchMapping("/{id}/status")
    @TechnicalAdminOnly
    public EngineeringRoleResponse changeStatus(
            @PathVariable UUID id, @Valid @RequestBody ChangeStatusRequest request) {
        return service.changeStatus(id, request);
    }

    @PutMapping("/{id}/competencies")
    @TechnicalAdminOnly
    public EngineeringRoleResponse replaceCompetencies(
            @PathVariable UUID id, @Valid @RequestBody ReplaceRoleCompetenciesRequest request) {
        return service.replaceCompetencies(id, request);
    }
}
