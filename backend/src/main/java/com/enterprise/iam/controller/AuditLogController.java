package com.enterprise.iam.controller;

import com.enterprise.iam.domain.AuditAction;
import com.enterprise.iam.domain.AuditOutcome;
import com.enterprise.iam.dto.AuditDtos.AuditLogDto;
import com.enterprise.iam.dto.PageResponse;
import com.enterprise.iam.security.IamUserPrincipal;
import com.enterprise.iam.service.AuditQueryService;
import com.enterprise.iam.util.PageRequests;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/audit-logs")
@Tag(name = "Audit logs")
public class AuditLogController {

    private final AuditQueryService auditQuery;

    public AuditLogController(AuditQueryService auditQuery) {
        this.auditQuery = auditQuery;
    }

    @Operation(summary = "Search the audit trail of the organization")
    @PreAuthorize("hasAuthority('AUDIT_READ')")
    @GetMapping
    public PageResponse<AuditLogDto> search(
            @AuthenticationPrincipal IamUserPrincipal actor,
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(required = false) AuditAction action,
            @RequestParam(required = false) AuditOutcome outcome,
            @RequestParam(required = false) UUID actorUserId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant until,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return auditQuery.search(actor, new AuditQueryService.Filter(organizationId, action, outcome, actorUserId, from, until),
                PageRequests.of(page, size, null, "desc", Set.of("createdAt"), "createdAt"));
    }
}
