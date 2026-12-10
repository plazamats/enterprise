package com.enterprise.iam.service;

import com.enterprise.iam.domain.AccessRequest;
import com.enterprise.iam.domain.AccessRequestEvent;
import com.enterprise.iam.domain.AccessRequestEventType;
import com.enterprise.iam.domain.AccessRequestStatus;
import com.enterprise.iam.domain.AuditAction;
import com.enterprise.iam.domain.Organization;
import com.enterprise.iam.domain.User;
import com.enterprise.iam.dto.AccessRequestDtos.AccessRequestDto;
import com.enterprise.iam.dto.AccessRequestDtos.CreateRequest;
import com.enterprise.iam.dto.PageResponse;
import com.enterprise.iam.exception.ApiException;
import com.enterprise.iam.mapper.AccessRequestMapper;
import com.enterprise.iam.repository.AccessRequestEventRepository;
import com.enterprise.iam.repository.AccessRequestRepository;
import com.enterprise.iam.repository.AccessRequestSpecifications;
import com.enterprise.iam.repository.OrganizationRepository;
import com.enterprise.iam.repository.UserRepository;
import com.enterprise.iam.security.IamUserPrincipal;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;





@Service
public class AccessRequestService {

    private final AccessRequestRepository requests;
    private final AccessRequestEventRepository events;
    private final OrganizationRepository organizations;
    private final UserRepository users;
    private final AuditService audit;
    private final AccessRequestMapper mapper;

    public AccessRequestService(AccessRequestRepository requests, AccessRequestEventRepository events,
                                OrganizationRepository organizations, UserRepository users, AuditService audit,
                                AccessRequestMapper mapper) {
        this.requests = requests;
        this.events = events;
        this.organizations = organizations;
        this.users = users;
        this.audit = audit;
        this.mapper = mapper;
    }

    @Transactional
    public AccessRequestDto create(IamUserPrincipal actor, CreateRequest body) {
        Organization organization = organizations.findById(actor.getOrganizationId())
                .orElseThrow(() -> ApiException.notFound("Organization not found"));
        User requester = users.findById(actor.getUserId()).orElseThrow(() -> ApiException.unauthorized("Unknown user"));
        AccessRequest request = requests.save(new AccessRequest(organization, requester, body.resourceName().trim(),
                body.accessLevel(), body.justification().trim()));
        events.save(new AccessRequestEvent(request, requester, AccessRequestEventType.CREATED, null));
        audit.success(AuditAction.ACCESS_REQUEST_CREATED, actor, "ACCESS_REQUEST", request.getId(),
                Map.of("resource", request.getResourceName(), "level", request.getAccessLevel().name()));
        return detail(request);
    }


    @Transactional(readOnly = true)
    public PageResponse<AccessRequestDto> mine(IamUserPrincipal actor, AccessRequestStatus status, Pageable pageable) {
        Specification<AccessRequest> spec = AccessRequestSpecifications.byRequester(actor.getUserId());
        if (status != null) {
            spec = spec.and(AccessRequestSpecifications.hasStatus(status));
        }
        return PageResponse.of(requests.findAll(spec, pageable), r -> mapper.toDto(r, null));
    }


    @Transactional(readOnly = true)
    public PageResponse<AccessRequestDto> list(IamUserPrincipal actor, AccessRequestStatus status, String text,
                                               Pageable pageable) {
        Specification<AccessRequest> spec = AccessRequestSpecifications.inOrganization(actor.getOrganizationId());
        if (status != null) {
            spec = spec.and(AccessRequestSpecifications.hasStatus(status));
        }
        if (text != null && !text.isBlank()) {
            spec = spec.and(AccessRequestSpecifications.resourceMatches(text));
        }
        return PageResponse.of(requests.findAll(spec, pageable), r -> mapper.toDto(r, null));
    }

    @Transactional(readOnly = true)
    public AccessRequestDto get(IamUserPrincipal actor, UUID id) {
        return detail(loadVisible(actor, id));
    }

    @Transactional
    public AccessRequestDto approve(IamUserPrincipal actor, UUID id, String comment) {
        return decide(actor, id, AccessRequestStatus.APPROVED, comment);
    }

    @Transactional
    public AccessRequestDto reject(IamUserPrincipal actor, UUID id, String comment) {
        if (comment == null || comment.isBlank()) {
            throw ApiException.badRequest("Explain why the request is rejected");
        }
        return decide(actor, id, AccessRequestStatus.REJECTED, comment);
    }

    @Transactional
    public AccessRequestDto comment(IamUserPrincipal actor, UUID id, String body) {
        AccessRequest request = loadVisible(actor, id);
        User author = users.findById(actor.getUserId()).orElseThrow(() -> ApiException.unauthorized("Unknown user"));
        events.save(new AccessRequestEvent(request, author, AccessRequestEventType.COMMENT, body.trim()));
        audit.success(AuditAction.ACCESS_REQUEST_COMMENTED, actor, "ACCESS_REQUEST", id, Map.of());
        return detail(request);
    }

    @Transactional
    public AccessRequestDto cancel(IamUserPrincipal actor, UUID id) {
        AccessRequest request = loadVisible(actor, id);
        if (!request.getRequester().getId().equals(actor.getUserId())) {
            throw ApiException.forbidden("NOT_REQUESTER", "Only the requester can cancel a request");
        }
        requirePending(request);
        request.cancel();
        events.save(new AccessRequestEvent(request, request.getRequester(), AccessRequestEventType.CANCELLED, null));
        audit.success(AuditAction.ACCESS_REQUEST_CANCELLED, actor, "ACCESS_REQUEST", id, Map.of());
        return detail(request);
    }

    private AccessRequestDto decide(IamUserPrincipal actor, UUID id, AccessRequestStatus outcome, String comment) {
        AccessRequest request = loadVisible(actor, id);
        if (request.getRequester().getId().equals(actor.getUserId())) {
            throw ApiException.forbidden("SELF_APPROVAL_FORBIDDEN", "You cannot decide your own request");
        }
        requirePending(request);
        User reviewer = users.findById(actor.getUserId()).orElseThrow(() -> ApiException.unauthorized("Unknown user"));
        String note = comment == null || comment.isBlank() ? null : comment.trim();
        request.decide(outcome, reviewer, note);
        boolean approved = outcome == AccessRequestStatus.APPROVED;
        events.save(new AccessRequestEvent(request, reviewer,
                approved ? AccessRequestEventType.APPROVED : AccessRequestEventType.REJECTED, note));
        audit.success(approved ? AuditAction.ACCESS_REQUEST_APPROVED : AuditAction.ACCESS_REQUEST_REJECTED,
                actor, "ACCESS_REQUEST", id, Map.of("requester", request.getRequester().getId().toString()));
        return detail(request);
    }

    private AccessRequest loadVisible(IamUserPrincipal actor, UUID id) {
        AccessRequest request = requests.findByIdAndOrganizationId(id, actor.getOrganizationId())
                .orElseThrow(() -> ApiException.notFound("Access request not found"));
        boolean owner = request.getRequester().getId().equals(actor.getUserId());
        if (!owner && !actor.hasPermission("ACCESS_REQUEST_READ")) {
            throw ApiException.notFound("Access request not found");
        }
        return request;
    }

    private static void requirePending(AccessRequest request) {
        if (request.getStatus() != AccessRequestStatus.PENDING) {
            throw ApiException.conflict("REQUEST_NOT_PENDING", "This request has already been " + request.getStatus().name().toLowerCase());
        }
    }

    private AccessRequestDto detail(AccessRequest request) {
        return mapper.toDto(request, events.findByAccessRequestIdOrderByCreatedAtAsc(request.getId()));
    }
}
