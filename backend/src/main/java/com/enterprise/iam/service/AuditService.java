package com.enterprise.iam.service;

import com.enterprise.iam.domain.AuditAction;
import com.enterprise.iam.domain.AuditLog;
import com.enterprise.iam.domain.AuditOutcome;
import com.enterprise.iam.repository.AuditLogRepository;
import com.enterprise.iam.security.IamUserPrincipal;
import com.enterprise.iam.util.ClientInfo;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;





@Service
public class AuditService {

    private final AuditLogRepository repository;

    public AuditService(AuditLogRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(AuditAction action, AuditOutcome outcome, UUID organizationId, UUID actorUserId,
                       String entityType, Object entityId, Map<String, Object> metadata) {
        repository.save(new AuditLog(organizationId, actorUserId, action, outcome, entityType,
                entityId == null ? null : String.valueOf(entityId),
                ClientInfo.ip(), ClientInfo.userAgent(), AuditSanitizer.sanitize(metadata)));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void success(AuditAction action, IamUserPrincipal actor, String entityType, Object entityId,
                        Map<String, Object> metadata) {
        repository.save(new AuditLog(actor.getOrganizationId(), actor.getUserId(), action, AuditOutcome.SUCCESS,
                entityType, entityId == null ? null : String.valueOf(entityId),
                ClientInfo.ip(), ClientInfo.userAgent(), AuditSanitizer.sanitize(metadata)));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void failure(AuditAction action, IamUserPrincipal actor, String entityType, Object entityId,
                        Map<String, Object> metadata) {
        repository.save(new AuditLog(actor.getOrganizationId(), actor.getUserId(), action, AuditOutcome.FAILURE,
                entityType, entityId == null ? null : String.valueOf(entityId),
                ClientInfo.ip(), ClientInfo.userAgent(), AuditSanitizer.sanitize(metadata)));
    }
}
