package com.enterprise.iam.security;

import com.enterprise.iam.domain.AuditAction;
import com.enterprise.iam.domain.Organization;
import com.enterprise.iam.domain.Role;
import com.enterprise.iam.domain.User;
import com.enterprise.iam.exception.ApiException;
import com.enterprise.iam.service.AuditService;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;





@Component
public class AccessPolicy {

    private final AuditService audit;

    public AccessPolicy(AuditService audit) {
        this.audit = audit;
    }


    public void requireTenantAccess(IamUserPrincipal actor, UUID organizationId) {
        if (!actor.isSuperAdmin() && !actor.getOrganizationId().equals(organizationId)) {
            throw ApiException.notFound("Resource not found");
        }
    }


    public void requireCanManage(IamUserPrincipal actor, User target) {
        requireTenantAccess(actor, target.getOrganization().getId());
        if (!actor.isSuperAdmin() && target.maxRank() >= actor.getMaxRank()) {
            blocked(actor, "TARGET_RANK_TOO_HIGH", "target", target.getId(), Map.of());
            throw ApiException.forbidden("TARGET_RANK_TOO_HIGH",
                    "You cannot manage a user whose role is equal to or higher than yours");
        }
    }


    public boolean canAssignRole(IamUserPrincipal actor, Role role) {
        return violation(actor, role) == null;
    }


    public void requireCanAssign(IamUserPrincipal actor, Organization targetOrganization, Role role) {
        if (role.getOrganization() != null && !role.getOrganization().getId().equals(targetOrganization.getId())) {
            throw ApiException.notFound("Role not found");
        }
        String violation = violation(actor, role);
        if (violation == null && IamUserPrincipal.SUPER_ADMIN.equals(role.getName()) && !targetOrganization.isPlatform()) {
            violation = "SUPER_ADMIN_PLATFORM_ONLY";
        }
        if (violation != null) {
            blocked(actor, violation, "role", role.getId(), Map.of("role", role.getName()));
            throw ApiException.forbidden(violation, messageFor(violation));
        }
    }


    public void requireHoldsPermissions(IamUserPrincipal actor, Iterable<String> codes) {
        for (String code : codes) {
            if (!actor.hasPermission(code)) {
                blocked(actor, "PERMISSION_NOT_HELD", "permission", code, Map.of("permission", code));
                throw ApiException.forbidden("PERMISSION_NOT_HELD",
                        "You cannot grant a permission you do not hold: " + code);
            }
        }
    }

    public void requireOutranks(IamUserPrincipal actor, int rank, String entityType, Object entityId) {
        if (!actor.isSuperAdmin() && rank >= actor.getMaxRank()) {
            blocked(actor, "RANK_TOO_HIGH", entityType, entityId, Map.of("rank", rank));
            throw ApiException.forbidden("RANK_TOO_HIGH", "The rank must be lower than your own highest role");
        }
    }

    private String violation(IamUserPrincipal actor, Role role) {
        if (!actor.hasPermission("ROLE_ASSIGN")) {
            return "ROLE_ASSIGN_NOT_ALLOWED";
        }
        if (IamUserPrincipal.SUPER_ADMIN.equals(role.getName())) {
            return actor.isSuperAdmin() ? null : "SUPER_ADMIN_NOT_ASSIGNABLE";
        }
        if (!actor.isSuperAdmin() && role.getRankLevel() >= actor.getMaxRank()) {
            return "ROLE_RANK_TOO_HIGH";
        }
        if (!actor.getPermissions().containsAll(role.permissionCodes())) {
            return "ROLE_EXCEEDS_YOUR_PERMISSIONS";
        }
        return null;
    }

    private static String messageFor(String violation) {
        return switch (violation) {
            case "ROLE_ASSIGN_NOT_ALLOWED" -> "You are not allowed to assign roles";
            case "SUPER_ADMIN_NOT_ASSIGNABLE" -> "Only a super administrator can assign SUPER_ADMIN";
            case "SUPER_ADMIN_PLATFORM_ONLY" -> "SUPER_ADMIN can only be held by platform staff";
            case "ROLE_RANK_TOO_HIGH" -> "You cannot assign a role equal to or higher than your own";
            default -> "This role contains permissions you do not hold";
        };
    }

    private void blocked(IamUserPrincipal actor, String reason, String entityType, Object entityId,
                         Map<String, Object> extra) {
        Map<String, Object> metadata = new java.util.LinkedHashMap<>(extra);
        metadata.put("reason", reason);
        audit.failure(AuditAction.PRIVILEGE_ESCALATION_BLOCKED, actor, entityType, entityId, metadata);
    }
}
