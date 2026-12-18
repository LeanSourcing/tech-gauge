package com.lean.techgauge.user;

import com.lean.techgauge.common.ChangeStatusRequest;
import com.lean.techgauge.common.PageQuery;
import com.lean.techgauge.common.PageResponse;
import com.lean.techgauge.security.TechnicalAdminOnly;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(UserController.PATH)
@TechnicalAdminOnly
class UserController {

    static final String PATH = "/api/v1/users";

    private final UserService service;

    UserController(UserService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<UserResponse> list(
            @ParameterObject UserFilter filter, @Valid @ParameterObject PageQuery pageQuery) {
        return service.list(filter, pageQuery);
    }

    @GetMapping("/{id}")
    public UserResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping
    public ResponseEntity<UserResponse> create(@Valid @RequestBody CreateUserRequest request, Authentication caller) {
        UserResponse created = service.create(request, callerId(caller));
        return ResponseEntity.created(URI.create(PATH + "/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    public UserResponse update(
            @PathVariable UUID id, @Valid @RequestBody UpdateUserRequest request, Authentication caller) {
        return service.update(id, request, callerId(caller));
    }

    @PutMapping("/{id}/roles")
    public UserResponse replaceRoles(
            @PathVariable UUID id, @Valid @RequestBody ReplaceUserRolesRequest request, Authentication caller) {
        return service.replaceRoles(id, request, callerId(caller));
    }

    @PatchMapping("/{id}/status")
    public UserResponse changeStatus(
            @PathVariable UUID id, @Valid @RequestBody ChangeStatusRequest request, Authentication caller) {
        return service.changeStatus(id, request, callerId(caller));
    }

    @PostMapping("/{id}/password-reset")
    public UserResponse resetPassword(
            @PathVariable UUID id, @Valid @RequestBody ResetPasswordRequest request, Authentication caller) {
        return service.resetPassword(id, request, callerId(caller));
    }

    /**
     * The caller's user ID, which is the principal name of every authenticated caller. Any other name is refused,
     * so that the rules about one's own account can never be skipped.
     */
    private static UUID callerId(Authentication caller) {
        try {
            return UUID.fromString(caller.getName());
        } catch (IllegalArgumentException notAUserId) {
            throw new AccessDeniedException("The caller is not identified by a user ID.");
        }
    }
}
