package com.enterprise.iam.service;

import com.enterprise.iam.domain.AuditAction;
import com.enterprise.iam.domain.AuditLog;
import com.enterprise.iam.domain.AuditOutcome;
import com.enterprise.iam.domain.User;
import com.enterprise.iam.dto.AuditDtos.AuditLogDto;
import com.enterprise.iam.dto.PageResponse;
import com.enterprise.iam.repository.AuditLogRepository;
import com.enterprise.iam.repository.AuditLogSpecifications;
import com.enterprise.iam.repository.UserRepository;
import com.enterprise.iam.security.IamUserPrincipal;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


@Service
public class AuditQueryService {

    public record Filter(UUID organizationId, AuditAction action, AuditOutcome outcome, UUID actorUserId,
                         Instant from, Instant until) {
    }

    private final AuditLogRepository logs;
    private final UserRepository users;
    private final UserService userService;

    public AuditQueryService(AuditLogRepository logs, UserRepository users, UserService userService) {
        this.logs = logs;
        this.users = users;
        this.userService = userService;
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogDto> search(IamUserPrincipal actor, Filter filter, Pageable pageable) {
        Specification<AuditLog> spec = Specification.where(null);
        if (!actor.isSuperAdmin()) {
            spec = spec.and(AuditLogSpecifications.inOrganization(actor.getOrganizationId()));
        } else if (filter.organizationId() != null) {
            spec = spec.and(AuditLogSpecifications.inOrganization(filter.organizationId()));
        }
        if (filter.action() != null) {
            spec = spec.and(AuditLogSpecifications.hasAction(filter.action()));
        }
        if (filter.outcome() != null) {
            spec = spec.and(AuditLogSpecifications.hasOutcome(filter.outcome()));
        }
        if (filter.actorUserId() != null) {
            spec = spec.and(AuditLogSpecifications.byActor(filter.actorUserId()));
        }
        if (filter.from() != null) {
            spec = spec.and(AuditLogSpecifications.from(filter.from()));
        }
        if (filter.until() != null) {
            spec = spec.and(AuditLogSpecifications.until(filter.until()));
        }
        return toResponse(logs.findAll(spec, pageable));
    }


    @Transactional(readOnly = true)
    public PageResponse<AuditLogDto> activityOf(IamUserPrincipal actor, UUID userId, Pageable pageable) {
        User target = userService.loadVisible(actor, userId);
        Specification<AuditLog> spec = AuditLogSpecifications.inOrganization(target.getOrganization().getId())
                .and(AuditLogSpecifications.aboutUser(userId));
        return toResponse(logs.findAll(spec, pageable));
    }

    PageResponse<AuditLogDto> toResponse(Page<AuditLog> page) {
        Set<UUID> actorIds = new HashSet<>();
        page.forEach(log -> {
            if (log.getActorUserId() != null) {
                actorIds.add(log.getActorUserId());
            }
        });
        Map<UUID, String> emails = new HashMap<>();
        users.findAllById(actorIds).forEach(u -> emails.put(u.getId(), u.getEmail()));
        return PageResponse.of(page, log -> new AuditLogDto(log.getId(), log.getOrganizationId(),
                log.getActorUserId(), log.getActorUserId() == null ? null : emails.get(log.getActorUserId()),
                log.getAction(), log.getOutcome(), log.getEntityType(), log.getEntityId(), log.getIpAddress(),
                log.getMetadata(), log.getCreatedAt()));
    }
}
