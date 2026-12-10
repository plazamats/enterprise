package com.enterprise.iam.controller;

import com.enterprise.iam.domain.UserStatus;
import com.enterprise.iam.dto.AuditDtos.AuditLogDto;
import com.enterprise.iam.dto.PageResponse;
import com.enterprise.iam.dto.UserDtos.CreateUserRequest;
import com.enterprise.iam.dto.UserDtos.UpdateRolesRequest;
import com.enterprise.iam.dto.UserDtos.UpdateUserRequest;
import com.enterprise.iam.dto.UserDtos.UserDto;
import com.enterprise.iam.security.IamUserPrincipal;
import com.enterprise.iam.service.AuditQueryService;
import com.enterprise.iam.service.UserService;
import com.enterprise.iam.util.PageRequests;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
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
@RequestMapping("/api/v1/users")
@Tag(name = "Users")
public class UserController {

    private static final Set<String> SORT_FIELDS =
            Set.of("firstName", "lastName", "email", "createdAt", "lastLoginAt", "status");

    private final UserService userService;
    private final AuditQueryService auditQuery;

    public UserController(UserService userService, AuditQueryService auditQuery) {
        this.userService = userService;
        this.auditQuery = auditQuery;
    }

    @Operation(summary = "Search and filter users of the organization")
    @PreAuthorize("hasAuthority('USER_READ')")
    @GetMapping
    public PageResponse<UserDto> search(@AuthenticationPrincipal IamUserPrincipal actor,
                                        @RequestParam(required = false) String q,
                                        @RequestParam(required = false) UserStatus status,
                                        @RequestParam(required = false) UUID roleId,
                                        @RequestParam(required = false) Boolean locked,
                                        @RequestParam(required = false) UUID organizationId,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int size,
                                        @RequestParam(required = false) String sortBy,
                                        @RequestParam(required = false) String direction) {
        var pageable = PageRequests.of(page, size, sortBy, direction == null && sortBy == null ? "asc" : direction,
                SORT_FIELDS, "lastName");
        return userService.search(actor, new UserService.SearchCriteria(q, status, roleId, locked, organizationId),
                pageable);
    }

    @Operation(summary = "Create a user and send an invitation email")
    @PreAuthorize("hasAuthority('USER_CREATE')")
    @PostMapping
    public ResponseEntity<UserDto> create(@AuthenticationPrincipal IamUserPrincipal actor,
                                          @Valid @RequestBody CreateUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(userService.create(actor, request));
    }

    @Operation(summary = "Get one user")
    @PreAuthorize("hasAuthority('USER_READ')")
    @GetMapping("/{id}")
    public UserDto get(@AuthenticationPrincipal IamUserPrincipal actor, @PathVariable UUID id) {
        return userService.get(actor, id);
    }

    @Operation(summary = "Update name, department or job title")
    @PreAuthorize("hasAuthority('USER_UPDATE')")
    @PatchMapping("/{id}")
    public UserDto update(@AuthenticationPrincipal IamUserPrincipal actor, @PathVariable UUID id,
                          @Valid @RequestBody UpdateUserRequest request) {
        return userService.update(actor, id, request);
    }

    @Operation(summary = "Replace the roles of a user")
    @PreAuthorize("hasAuthority('ROLE_ASSIGN')")
    @PutMapping("/{id}/roles")
    public UserDto updateRoles(@AuthenticationPrincipal IamUserPrincipal actor, @PathVariable UUID id,
                               @Valid @RequestBody UpdateRolesRequest request) {
        return userService.updateRoles(actor, id, request);
    }

    @Operation(summary = "Lock an account")
    @PreAuthorize("hasAuthority('USER_LOCK')")
    @PostMapping("/{id}/lock")
    public UserDto lock(@AuthenticationPrincipal IamUserPrincipal actor, @PathVariable UUID id) {
        return userService.lock(actor, id);
    }

    @Operation(summary = "Unlock an account and clear failed attempts")
    @PreAuthorize("hasAuthority('USER_LOCK')")
    @PostMapping("/{id}/unlock")
    public UserDto unlock(@AuthenticationPrincipal IamUserPrincipal actor, @PathVariable UUID id) {
        return userService.unlock(actor, id);
    }

    @Operation(summary = "Deactivate an account")
    @PreAuthorize("hasAuthority('USER_UPDATE')")
    @PostMapping("/{id}/deactivate")
    public UserDto deactivate(@AuthenticationPrincipal IamUserPrincipal actor, @PathVariable UUID id) {
        return userService.deactivate(actor, id);
    }

    @Operation(summary = "Reactivate an account")
    @PreAuthorize("hasAuthority('USER_UPDATE')")
    @PostMapping("/{id}/activate")
    public UserDto activate(@AuthenticationPrincipal IamUserPrincipal actor, @PathVariable UUID id) {
        return userService.activate(actor, id);
    }

    @Operation(summary = "Remove a user's MFA enrollment so they can enroll again")
    @PreAuthorize("hasAuthority('USER_UPDATE')")
    @PostMapping("/{id}/mfa/reset")
    public ResponseEntity<Void> resetMfa(@AuthenticationPrincipal IamUserPrincipal actor, @PathVariable UUID id) {
        userService.resetMfa(actor, id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Delete a user (personal data is removed, audit history is kept)")
    @PreAuthorize("hasAuthority('USER_DELETE')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal IamUserPrincipal actor, @PathVariable UUID id) {
        userService.delete(actor, id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Activity of a user from the audit trail")
    @PreAuthorize("hasAuthority('AUDIT_READ')")
    @GetMapping("/{id}/activity")
    public PageResponse<AuditLogDto> activity(@AuthenticationPrincipal IamUserPrincipal actor, @PathVariable UUID id,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size) {
        return auditQuery.activityOf(actor, id,
                PageRequests.of(page, size, null, "desc", Set.of("createdAt"), "createdAt"));
    }
}
