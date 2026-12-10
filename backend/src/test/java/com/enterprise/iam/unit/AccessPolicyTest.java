package com.enterprise.iam.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.enterprise.iam.domain.Organization;
import com.enterprise.iam.domain.Permission;
import com.enterprise.iam.domain.Role;
import com.enterprise.iam.domain.User;
import com.enterprise.iam.exception.ApiException;
import com.enterprise.iam.security.AccessPolicy;
import com.enterprise.iam.security.IamUserPrincipal;
import com.enterprise.iam.service.AuditService;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class AccessPolicyTest {

    private final AuditService audit = mock(AuditService.class);
    private final AccessPolicy policy = new AccessPolicy(audit);

    private static <T> T withId(T entity) {
        ReflectionTestUtils.setField(entity, "id", UUID.randomUUID());
        return entity;
    }

    private static Permission permission(String code) {
        Permission permission = mock(Permission.class);
        when(permission.getCode()).thenReturn(code);
        return permission;
    }

    private static Role role(Organization org, String name, int rank, String... codes) {
        Role role = withId(new Role(org, name, null, rank));
        Set<Permission> permissions = new java.util.HashSet<>();
        for (String code : codes) {
            permissions.add(permission(code));
        }
        role.setPermissions(permissions);
        return role;
    }

    private static IamUserPrincipal principal(Organization org, Role... roles) {
        User user = withId(new User(org, "someone@example.test", "S", "O"));
        user.setRoles(Set.of(roles));
        return IamUserPrincipal.from(user, UUID.randomUUID(), "jti", false);
    }

    private final Organization acme = withId(new Organization("Acme", "acme", false));
    private final Organization globex = withId(new Organization("Globex", "globex", false));
    private final Organization platform = withId(new Organization("Platform", "platform", true));

    @Test
    void anotherTenantLooksLikeItDoesNotExist() {
        IamUserPrincipal admin = principal(acme, role(null, "ADMIN", 80, "ROLE_ASSIGN"));
        assertThatThrownBy(() -> policy.requireTenantAccess(admin, globex.getId()))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus().value()).isEqualTo(404));
        policy.requireTenantAccess(admin, acme.getId());
    }

    @Test
    void superAdminOfThePlatformOrganizationCrossesTenants() {
        IamUserPrincipal superAdmin = principal(platform, role(null, "SUPER_ADMIN", 100, "ROLE_ASSIGN"));
        assertThat(superAdmin.isSuperAdmin()).isTrue();
        policy.requireTenantAccess(superAdmin, globex.getId());
    }

    @Test
    void aRoleNamedSuperAdminInATenantGrantsNoPlatformPower() {
        IamUserPrincipal impostor = principal(acme, role(null, "SUPER_ADMIN", 100, "ROLE_ASSIGN"));
        assertThat(impostor.isSuperAdmin()).isFalse();
        assertThatThrownBy(() -> policy.requireTenantAccess(impostor, globex.getId())).isInstanceOf(ApiException.class);
    }

    @Test
    void cannotAssignARoleOfEqualOrHigherRank() {
        IamUserPrincipal hr = principal(acme, role(null, "HR_MANAGER", 60, "ROLE_ASSIGN", "USER_READ"));
        Role admin = role(null, "ADMIN", 80, "USER_READ");
        Role peer = role(null, "PEER", 60, "USER_READ");
        Role lower = role(null, "MANAGER", 40, "USER_READ");

        assertThatThrownBy(() -> policy.requireCanAssign(hr, acme, admin)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> policy.requireCanAssign(hr, acme, peer)).isInstanceOf(ApiException.class);
        policy.requireCanAssign(hr, acme, lower);
    }

    @Test
    void cannotAssignARoleCarryingPermissionsTheActorLacks() {
        IamUserPrincipal hr = principal(acme, role(null, "HR_MANAGER", 60, "ROLE_ASSIGN", "USER_READ"));
        Role sneaky = role(acme, "SNEAKY", 20, "USER_READ", "AUDIT_READ");
        assertThatThrownBy(() -> policy.requireCanAssign(hr, acme, sneaky))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo("ROLE_EXCEEDS_YOUR_PERMISSIONS"));
    }

    @Test
    void onlyASuperAdminCanAssignSuperAdmin() {
        IamUserPrincipal admin = principal(acme, role(null, "ADMIN", 80, "ROLE_ASSIGN"));
        Role superAdmin = role(null, "SUPER_ADMIN", 100, "ROLE_ASSIGN");
        assertThatThrownBy(() -> policy.requireCanAssign(admin, acme, superAdmin))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo("SUPER_ADMIN_NOT_ASSIGNABLE"));

        IamUserPrincipal platformAdmin = principal(platform, role(null, "SUPER_ADMIN", 100, "ROLE_ASSIGN"));
        policy.requireCanAssign(platformAdmin, platform, superAdmin);
        assertThatThrownBy(() -> policy.requireCanAssign(platformAdmin, acme, superAdmin))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo("SUPER_ADMIN_PLATFORM_ONLY"));
    }

    @Test
    void assigningRequiresTheRoleAssignPermission() {
        IamUserPrincipal manager = principal(acme, role(null, "MANAGER", 40, "USER_READ"));
        Role employee = role(null, "EMPLOYEE", 10);
        assertThat(policy.canAssignRole(manager, employee)).isFalse();
    }

    @Test
    void customRolesOfAnotherOrganizationCannotBeUsed() {
        IamUserPrincipal admin = principal(acme, role(null, "ADMIN", 80, "ROLE_ASSIGN", "USER_READ"));
        Role foreign = role(globex, "FOREIGN", 20, "USER_READ");
        assertThatThrownBy(() -> policy.requireCanAssign(admin, acme, foreign))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus().value()).isEqualTo(404));
    }

    @Test
    void cannotManageUsersOfEqualOrHigherRank() {
        IamUserPrincipal hr = principal(acme, role(null, "HR_MANAGER", 60, "USER_UPDATE"));
        User admin = withId(new User(acme, "admin@example.test", "A", "D"));
        admin.setRoles(Set.of(role(null, "ADMIN", 80)));
        User employee = withId(new User(acme, "emp@example.test", "E", "M"));
        employee.setRoles(Set.of(role(null, "EMPLOYEE", 10)));

        assertThatThrownBy(() -> policy.requireCanManage(hr, admin)).isInstanceOf(ApiException.class);
        policy.requireCanManage(hr, employee);
    }

    @Test
    void cannotGrantPermissionsTheActorDoesNotHold() {
        IamUserPrincipal admin = principal(acme, role(null, "ADMIN", 80, "USER_READ"));
        policy.requireHoldsPermissions(admin, Set.of("USER_READ"));
        assertThatThrownBy(() -> policy.requireHoldsPermissions(admin, Set.of("USER_READ", "ORGANIZATION_CREATE")))
                .isInstanceOf(ApiException.class);
    }
}
