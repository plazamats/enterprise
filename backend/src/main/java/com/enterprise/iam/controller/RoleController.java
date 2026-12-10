package com.enterprise.iam.controller;

import com.enterprise.iam.dto.RoleDtos.CreateRoleRequest;
import com.enterprise.iam.dto.RoleDtos.PermissionDto;
import com.enterprise.iam.dto.RoleDtos.RoleDto;
import com.enterprise.iam.dto.RoleDtos.UpdateRoleRequest;
import com.enterprise.iam.security.IamUserPrincipal;
import com.enterprise.iam.service.RoleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Roles and permissions")
public class RoleController {

    private final RoleService roleService;

    public RoleController(RoleService roleService) {
        this.roleService = roleService;
    }

    @Operation(summary = "Roles available in the organization, with the permissions each one carries")
    @PreAuthorize("hasAuthority('ROLE_READ')")
    @GetMapping("/roles")
    public List<RoleDto> roles(@AuthenticationPrincipal IamUserPrincipal actor) {
        return roleService.list(actor);
    }

    @Operation(summary = "Create a custom role")
    @PreAuthorize("hasAuthority('ROLE_MANAGE')")
    @PostMapping("/roles")
    public ResponseEntity<RoleDto> create(@AuthenticationPrincipal IamUserPrincipal actor,
                                          @Valid @RequestBody CreateRoleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(roleService.create(actor, request));
    }

    @Operation(summary = "Change a custom role's description, rank or permissions")
    @PreAuthorize("hasAuthority('ROLE_MANAGE')")
    @PutMapping("/roles/{id}")
    public RoleDto update(@AuthenticationPrincipal IamUserPrincipal actor, @PathVariable UUID id,
                          @Valid @RequestBody UpdateRoleRequest request) {
        return roleService.update(actor, id, request);
    }

    @Operation(summary = "Delete a custom role that nobody holds")
    @PreAuthorize("hasAuthority('ROLE_MANAGE')")
    @DeleteMapping("/roles/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal IamUserPrincipal actor, @PathVariable UUID id) {
        roleService.delete(actor, id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "The permission catalog")
    @PreAuthorize("hasAuthority('PERMISSION_READ')")
    @GetMapping("/permissions")
    public List<PermissionDto> permissions() {
        return roleService.listPermissions();
    }
}
