package com.lean.techgauge.engineeringrole;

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
            @RequestParam(required = false) Long seniorityLevelId,
            @RequestParam(required = false) String search,
            @Valid @ParameterObject PageQuery pageQuery) {
        return service.list(active, seniorityLevelId, search, pageQuery);
    }

    @GetMapping("/{id}")
    @AnyApplicationRole
    public EngineeringRoleResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @TechnicalAdminOnly
    public ResponseEntity<EngineeringRoleResponse> create(@Valid @RequestBody CreateEngineeringRoleRequest request,
            Authentication caller) {
        EngineeringRoleResponse created = service.create(request, CurrentUser.id(caller));
        return ResponseEntity.created(URI.create(PATH + "/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @TechnicalAdminOnly
    public EngineeringRoleResponse update(
            @PathVariable Long id, @Valid @RequestBody UpdateEngineeringRoleRequest request, Authentication caller) {
        return service.update(id, request, CurrentUser.id(caller));
    }

    @PatchMapping("/{id}/status")
    @TechnicalAdminOnly
    public EngineeringRoleResponse changeStatus(
            @PathVariable Long id, @Valid @RequestBody ChangeStatusRequest request, Authentication caller) {
        return service.changeStatus(id, request, CurrentUser.id(caller));
    }

    @PutMapping("/{id}/competencies")
    @TechnicalAdminOnly
    public EngineeringRoleResponse replaceCompetencies(
            @PathVariable Long id, @Valid @RequestBody ReplaceRoleCompetenciesRequest request, Authentication caller) {
        return service.replaceCompetencies(id, request, CurrentUser.id(caller));
    }
}
