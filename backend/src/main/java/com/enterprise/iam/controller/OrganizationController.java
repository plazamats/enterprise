package com.enterprise.iam.controller;

import com.enterprise.iam.dto.OrganizationDtos.CreateOrganizationRequest;
import com.enterprise.iam.dto.OrganizationDtos.MemberDto;
import com.enterprise.iam.dto.OrganizationDtos.OrganizationDto;
import com.enterprise.iam.dto.OrganizationDtos.UpdateOrganizationRequest;
import com.enterprise.iam.dto.PageResponse;
import com.enterprise.iam.security.IamUserPrincipal;
import com.enterprise.iam.service.OrganizationService;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/organizations")
@Tag(name = "Organizations")
public class OrganizationController {

    private final OrganizationService organizationService;

    public OrganizationController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    @Operation(summary = "Organizations visible to the caller: all of them for platform admins, otherwise their own")
    @PreAuthorize("hasAuthority('ORGANIZATION_READ')")
    @GetMapping
    public PageResponse<OrganizationDto> list(@AuthenticationPrincipal IamUserPrincipal actor,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size) {
        return organizationService.list(actor,
                PageRequests.of(page, size, "name", "asc", Set.of("name", "createdAt"), "name"));
    }

    @Operation(summary = "Create an organization with its first administrator (platform admins only)")
    @PreAuthorize("hasAuthority('ORGANIZATION_CREATE')")
    @PostMapping
    public ResponseEntity<OrganizationDto> create(@AuthenticationPrincipal IamUserPrincipal actor,
                                                  @Valid @RequestBody CreateOrganizationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(organizationService.create(actor, request));
    }

    @Operation(summary = "Get one organization")
    @PreAuthorize("hasAuthority('ORGANIZATION_READ')")
    @GetMapping("/{id}")
    public OrganizationDto get(@AuthenticationPrincipal IamUserPrincipal actor, @PathVariable UUID id) {
        return organizationService.get(actor, id);
    }

    @Operation(summary = "Change organization settings")
    @PreAuthorize("hasAuthority('ORGANIZATION_MANAGE')")
    @PatchMapping("/{id}")
    public OrganizationDto update(@AuthenticationPrincipal IamUserPrincipal actor, @PathVariable UUID id,
                                  @Valid @RequestBody UpdateOrganizationRequest request) {
        return organizationService.update(actor, id, request);
    }

    @Operation(summary = "Suspend an organization and end all its sessions (platform admins only)")
    @PreAuthorize("hasAuthority('ORGANIZATION_CREATE')")
    @PostMapping("/{id}/suspend")
    public OrganizationDto suspend(@AuthenticationPrincipal IamUserPrincipal actor, @PathVariable UUID id) {
        return organizationService.suspend(actor, id);
    }

    @Operation(summary = "Reactivate an organization (platform admins only)")
    @PreAuthorize("hasAuthority('ORGANIZATION_CREATE')")
    @PostMapping("/{id}/activate")
    public OrganizationDto activate(@AuthenticationPrincipal IamUserPrincipal actor, @PathVariable UUID id) {
        return organizationService.activate(actor, id);
    }

    @Operation(summary = "Members of an organization")
    @PreAuthorize("hasAuthority('ORGANIZATION_READ')")
    @GetMapping("/{id}/members")
    public PageResponse<MemberDto> members(@AuthenticationPrincipal IamUserPrincipal actor, @PathVariable UUID id,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size) {
        return organizationService.members(actor, id,
                PageRequests.of(page, size, "joinedAt", "asc", Set.of("joinedAt"), "joinedAt"));
    }
}
