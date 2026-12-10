package com.enterprise.iam.mapper;

import com.enterprise.iam.domain.Permission;
import com.enterprise.iam.domain.Role;
import com.enterprise.iam.dto.RoleDtos.PermissionDto;
import com.enterprise.iam.dto.RoleDtos.RoleDto;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class RoleMapper {

    public RoleDto toDto(Role role, boolean assignable) {
        List<String> codes = role.getPermissions().stream().map(Permission::getCode).sorted().toList();
        return new RoleDto(role.getId(), role.getOrganization() == null ? null : role.getOrganization().getId(),
                role.getName(), role.getDescription(), role.getRankLevel(), role.isSystemRole(), codes, assignable);
    }

    public PermissionDto toDto(Permission permission) {
        return new PermissionDto(permission.getCode(), permission.getDescription(), permission.getCategory());
    }
}
