package com.enterprise.iam.service;

import com.enterprise.iam.domain.AuditAction;
import com.enterprise.iam.domain.Organization;
import com.enterprise.iam.domain.Permission;
import com.enterprise.iam.domain.Role;
import com.enterprise.iam.dto.RoleDtos.CreateRoleRequest;
import com.enterprise.iam.dto.RoleDtos.PermissionDto;
import com.enterprise.iam.dto.RoleDtos.RoleDto;
import com.enterprise.iam.dto.RoleDtos.UpdateRoleRequest;
import com.enterprise.iam.exception.ApiException;
import com.enterprise.iam.mapper.RoleMapper;
import com.enterprise.iam.repository.OrganizationRepository;
import com.enterprise.iam.repository.PermissionRepository;
import com.enterprise.iam.repository.RoleRepository;
import com.enterprise.iam.security.AccessPolicy;
import com.enterprise.iam.security.IamUserPrincipal;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


@Service
public class RoleService {

    private final RoleRepository roles;
    private final PermissionRepository permissions;
    private final OrganizationRepository organizations;
    private final AccessPolicy policy;
    private final AuditService audit;
    private final RoleMapper mapper;

    public RoleService(RoleRepository roles, PermissionRepository permissions, OrganizationRepository organizations,
                       AccessPolicy policy, AuditService audit, RoleMapper mapper) {
        this.roles = roles;
        this.permissions = permissions;
        this.organizations = organizations;
        this.policy = policy;
        this.audit = audit;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<RoleDto> list(IamUserPrincipal actor) {
        return roles.findVisibleToOrganization(actor.getOrganizationId()).stream()
                .map(role -> mapper.toDto(role, policy.canAssignRole(actor, role)))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PermissionDto> listPermissions() {
        return permissions.findAllByOrderByCategoryAscCodeAsc().stream().map(mapper::toDto).toList();
    }

    @Transactional
    public RoleDto create(IamUserPrincipal actor, CreateRoleRequest request) {
        Organization organization = organizations.findById(actor.getOrganizationId())
                .orElseThrow(() -> ApiException.notFound("Organization not found"));
        if (roles.existsVisibleName(request.name(), organization.getId())) {
            throw ApiException.conflict("ROLE_NAME_TAKEN", "A role with this name already exists");
        }
        policy.requireOutranks(actor, request.rank(), "role", request.name());
        Set<Permission> granted = resolvePermissions(request.permissionCodes());
        policy.requireHoldsPermissions(actor, codes(granted));

        Role role = new Role(organization, request.name(), blankToNull(request.description()), request.rank());
        role.setPermissions(granted);
        roles.save(role);
        audit.success(AuditAction.ROLE_CREATED, actor, "ROLE", role.getId(),
                Map.of("name", role.getName(), "permissions", String.join(",", new TreeSet<>(codes(granted)))));
        return mapper.toDto(role, true);
    }

    @Transactional
    public RoleDto update(IamUserPrincipal actor, UUID id, UpdateRoleRequest request) {
        Role role = loadManageable(actor, id);
        policy.requireOutranks(actor, role.getRankLevel(), "role", id);

        if (request.rank() != null) {
            policy.requireOutranks(actor, request.rank(), "role", id);
            role.setRankLevel(request.rank());
        }
        if (request.description() != null) {
            role.setDescription(blankToNull(request.description()));
        }
        boolean permissionsChanged = false;
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("name", role.getName());
        if (request.permissionCodes() != null) {
            Set<Permission> requested = resolvePermissions(request.permissionCodes());
            Set<String> before = role.permissionCodes();
            Set<String> after = codes(requested);
            Set<String> added = new TreeSet<>(after);
            added.removeAll(before);
            Set<String> removed = new TreeSet<>(before);
            removed.removeAll(after);
            policy.requireHoldsPermissions(actor, added);
            if (!added.isEmpty() || !removed.isEmpty()) {
                role.setPermissions(requested);
                permissionsChanged = true;
                metadata.put("added", String.join(",", added));
                metadata.put("removed", String.join(",", removed));
            }
        }
        audit.success(permissionsChanged ? AuditAction.PERMISSION_CHANGED : AuditAction.ROLE_UPDATED,
                actor, "ROLE", id, metadata);
        return mapper.toDto(role, policy.canAssignRole(actor, role));
    }

    @Transactional
    public void delete(IamUserPrincipal actor, UUID id) {
        Role role = loadManageable(actor, id);
        policy.requireOutranks(actor, role.getRankLevel(), "role", id);
        if (roles.isAssigned(id)) {
            throw ApiException.conflict("ROLE_IN_USE", "Remove this role from all users before deleting it");
        }
        roles.delete(role);
        audit.success(AuditAction.ROLE_DELETED, actor, "ROLE", id, Map.of("name", role.getName()));
    }


    private Role loadManageable(IamUserPrincipal actor, UUID id) {
        Role role = roles.findAllWithPermissions(Set.of(id)).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("Role not found"));
        if (role.isSystemRole()) {
            throw ApiException.forbidden("SYSTEM_ROLE_IMMUTABLE", "System roles cannot be changed");
        }
        if (role.getOrganization() == null || !role.getOrganization().getId().equals(actor.getOrganizationId())) {
            throw ApiException.notFound("Role not found");
        }
        return role;
    }

    private Set<Permission> resolvePermissions(List<String> requestedCodes) {
        Set<String> distinct = new HashSet<>(requestedCodes);
        List<Permission> found = permissions.findByCodeIn(distinct);
        if (found.size() != distinct.size()) {
            throw ApiException.badRequest("One or more permissions do not exist");
        }
        return new HashSet<>(found);
    }

    private static Set<String> codes(Set<Permission> set) {
        Set<String> result = new HashSet<>();
        set.forEach(p -> result.add(p.getCode()));
        return result;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
