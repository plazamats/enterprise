package com.enterprise.iam.controller;

import com.enterprise.iam.domain.AccessRequestStatus;
import com.enterprise.iam.dto.AccessRequestDtos.AccessRequestDto;
import com.enterprise.iam.dto.AccessRequestDtos.CommentRequest;
import com.enterprise.iam.dto.AccessRequestDtos.CreateRequest;
import com.enterprise.iam.dto.AccessRequestDtos.DecisionRequest;
import com.enterprise.iam.dto.PageResponse;
import com.enterprise.iam.security.IamUserPrincipal;
import com.enterprise.iam.service.AccessRequestService;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/access-requests")
@Tag(name = "Access requests")
public class AccessRequestController {

    private static final Set<String> SORT_FIELDS = Set.of("createdAt", "status", "resourceName");

    private final AccessRequestService service;

    public AccessRequestController(AccessRequestService service) {
        this.service = service;
    }

    @Operation(summary = "Request access to a restricted resource")
    @PreAuthorize("hasAuthority('ACCESS_REQUEST_CREATE')")
    @PostMapping
    public ResponseEntity<AccessRequestDto> create(@AuthenticationPrincipal IamUserPrincipal actor,
                                                   @Valid @RequestBody CreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(actor, request));
    }

    @Operation(summary = "The caller's own requests")
    @GetMapping("/mine")
    public PageResponse<AccessRequestDto> mine(@AuthenticationPrincipal IamUserPrincipal actor,
                                               @RequestParam(required = false) AccessRequestStatus status,
                                               @RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "20") int size) {
        return service.mine(actor, status, PageRequests.of(page, size, null, "desc", SORT_FIELDS, "createdAt"));
    }

    @Operation(summary = "Every request in the organization (reviewers)")
    @PreAuthorize("hasAuthority('ACCESS_REQUEST_READ')")
    @GetMapping
    public PageResponse<AccessRequestDto> list(@AuthenticationPrincipal IamUserPrincipal actor,
                                               @RequestParam(required = false) AccessRequestStatus status,
                                               @RequestParam(required = false) String q,
                                               @RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "20") int size,
                                               @RequestParam(required = false) String sortBy,
                                               @RequestParam(required = false) String direction) {
        return service.list(actor, status, q, PageRequests.of(page, size, sortBy, direction, SORT_FIELDS, "createdAt"));
    }

    @Operation(summary = "One request with its full history")
    @GetMapping("/{id}")
    public AccessRequestDto get(@AuthenticationPrincipal IamUserPrincipal actor, @PathVariable UUID id) {
        return service.get(actor, id);
    }

    @Operation(summary = "Approve a request")
    @PreAuthorize("hasAuthority('ACCESS_REQUEST_APPROVE')")
    @PostMapping("/{id}/approve")
    public AccessRequestDto approve(@AuthenticationPrincipal IamUserPrincipal actor, @PathVariable UUID id,
                                    @Valid @RequestBody(required = false) DecisionRequest request) {
        return service.approve(actor, id, request == null ? null : request.comment());
    }

    @Operation(summary = "Reject a request; a comment is required")
    @PreAuthorize("hasAuthority('ACCESS_REQUEST_APPROVE')")
    @PostMapping("/{id}/reject")
    public AccessRequestDto reject(@AuthenticationPrincipal IamUserPrincipal actor, @PathVariable UUID id,
                                   @Valid @RequestBody(required = false) DecisionRequest request) {
        return service.reject(actor, id, request == null ? null : request.comment());
    }

    @Operation(summary = "Add a comment to a request")
    @PostMapping("/{id}/comments")
    public AccessRequestDto comment(@AuthenticationPrincipal IamUserPrincipal actor, @PathVariable UUID id,
                                    @Valid @RequestBody CommentRequest request) {
        return service.comment(actor, id, request.body());
    }

    @Operation(summary = "Cancel your own pending request")
    @PostMapping("/{id}/cancel")
    public AccessRequestDto cancel(@AuthenticationPrincipal IamUserPrincipal actor, @PathVariable UUID id) {
        return service.cancel(actor, id);
    }
}
