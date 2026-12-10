package com.enterprise.iam.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.enterprise.iam.domain.AuditAction;
import com.enterprise.iam.domain.Organization;
import com.enterprise.iam.domain.User;
import com.fasterxml.jackson.databind.JsonNode;
import com.enterprise.iam.support.AbstractIntegrationTest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RbacIT extends AbstractIntegrationTest {

    private String rolesUrl(User target) {
        return "/api/v1/users/" + target.getId() + "/roles";
    }

    @Test
    void anEmployeeCannotReachAnyAdministrativeEndpoint() throws Exception {
        Organization org = newOrganization("Rbac Ltd");
        User employee = newUser(org, "employee", "EMPLOYEE");
        User other = newUser(org, "other", "EMPLOYEE");
        Session session = login(employee);

        apiGet("/api/v1/users", session).andExpect(status().isForbidden());
        apiGet("/api/v1/users/" + other.getId(), session).andExpect(status().isForbidden());
        apiPost("/api/v1/users", Map.of("email", uniqueEmail("new"), "firstName", "A", "lastName", "B"), session)
                .andExpect(status().isForbidden());
        apiPatch("/api/v1/users/" + other.getId(), Map.of("firstName", "Hacked"), session).andExpect(status().isForbidden());
        apiPost("/api/v1/users/" + other.getId() + "/lock", null, session).andExpect(status().isForbidden());
        apiDelete("/api/v1/users/" + other.getId(), session).andExpect(status().isForbidden());
        apiGet("/api/v1/roles", session).andExpect(status().isForbidden());
        apiGet("/api/v1/permissions", session).andExpect(status().isForbidden());
        apiGet("/api/v1/audit-logs", session).andExpect(status().isForbidden());
        apiGet("/api/v1/dashboard", session).andExpect(status().isForbidden());
        apiGet("/api/v1/organizations", session).andExpect(status().isForbidden());
        apiPost("/api/v1/organizations",
                Map.of("name", "Evil Corp", "adminEmail", uniqueEmail("evil"), "adminFirstName", "E", "adminLastName", "V"),
                session).andExpect(status().isForbidden());
        apiGet("/api/v1/access-requests", session).andExpect(status().isForbidden());

        assertThat(auditCount(AuditAction.ACCESS_DENIED, employee.getId())).isGreaterThanOrEqualTo(5);
        assertThat(reload(other).get(0).getFirstName()).isNotEqualTo("Hacked");
    }

    @Test
    void anonymousCallersGetUnauthorizedEverywhere() throws Exception {
        for (String url : List.of("/api/v1/users", "/api/v1/roles", "/api/v1/audit-logs", "/api/v1/dashboard",
                "/api/v1/organizations", "/api/v1/access-requests", "/api/v1/me", "/api/v1/auth/sessions")) {
            apiGet(url, null).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void aManagerCannotAssignSuperAdmin() throws Exception {
        Organization org = newOrganization("Manager Ltd");
        User manager = newUser(org, "manager", "MANAGER");
        User employee = newUser(org, "employee", "EMPLOYEE");
        Session session = login(manager);

        apiPut(rolesUrl(employee), Map.of("roleIds", List.of(roleId("SUPER_ADMIN"))), session)
                .andExpect(status().isForbidden());

        assertThat(reload(employee).get(0).getRoles()).extracting(r -> r.getName()).containsExactly("EMPLOYEE");
    }

    @Test
    void anOrganizationAdminCannotAssignSuperAdminEither() throws Exception {
        Organization org = newOrganization("Admin Ltd");
        User admin = newUser(org, "admin", "ADMIN");
        User employee = newUser(org, "employee", "EMPLOYEE");
        Session session = login(admin);

        apiPut(rolesUrl(employee), Map.of("roleIds", List.of(roleId("SUPER_ADMIN"))), session)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SUPER_ADMIN_NOT_ASSIGNABLE"));

        assertThat(auditCount(AuditAction.PRIVILEGE_ESCALATION_BLOCKED, admin.getId())).isEqualTo(1);
        assertThat(reload(employee).get(0).getRoles()).extracting(r -> r.getName()).containsExactly("EMPLOYEE");
    }

    @Test
    void anHrManagerCannotPromoteAnyoneToAdmin() throws Exception {
        Organization org = newOrganization("Hr Ltd");
        User hr = newUser(org, "hr", "HR_MANAGER");
        User employee = newUser(org, "employee", "EMPLOYEE");

        apiPut(rolesUrl(employee), Map.of("roleIds", List.of(roleId("ADMIN"))), login(hr))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ROLE_RANK_TOO_HIGH"));
    }

    @Test
    void anHrManagerCanPromoteAnEmployeeToManager() throws Exception {
        Organization org = newOrganization("Promote Ltd");
        User hr = newUser(org, "hr", "HR_MANAGER");
        User employee = newUser(org, "employee", "EMPLOYEE");

        apiPut(rolesUrl(employee), Map.of("roleIds", List.of(roleId("MANAGER"))), login(hr))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles[0].name").value("MANAGER"));

        assertThat(auditCount(AuditAction.ROLE_ASSIGNED, hr.getId())).isEqualTo(1);
    }

    @Test
    void nobodyCanChangeTheirOwnRoles() throws Exception {
        Organization org = newOrganization("Self Ltd");
        User admin = newUser(org, "admin", "ADMIN");

        apiPut(rolesUrl(admin), Map.of("roleIds", List.of(roleId("ADMIN"), roleId("HR_MANAGER"))), login(admin))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CANNOT_TARGET_SELF"));
    }

    @Test
    void youCannotManageSomeoneWhoOutranksYou() throws Exception {
        Organization org = newOrganization("Rank Ltd");
        User hr = newUser(org, "hr", "HR_MANAGER");
        User admin = newUser(org, "admin", "ADMIN");
        Session session = login(hr);

        apiPatch("/api/v1/users/" + admin.getId(), Map.of("firstName", "Hijacked"), session)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("TARGET_RANK_TOO_HIGH"));
        apiPost("/api/v1/users/" + admin.getId() + "/lock", null, session).andExpect(status().isForbidden());
        apiPost("/api/v1/users/" + admin.getId() + "/deactivate", null, session).andExpect(status().isForbidden());
        assertThat(reload(admin).get(0).getFirstName()).isEqualTo("Test");
    }

    @Test
    void customRolesCannotCarryPermissionsTheCreatorLacks() throws Exception {
        Organization org = newOrganization("Custom Ltd");
        Session admin = login(newUser(org, "admin", "ADMIN"));

        apiPost("/api/v1/roles", Map.of("name", "SNEAKY", "rank", 50, "permissionCodes", List.of("ORGANIZATION_CREATE")), admin)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PERMISSION_NOT_HELD"));
        apiPost("/api/v1/roles", Map.of("name", "TOO_HIGH", "rank", 80, "permissionCodes", List.of("USER_READ")), admin)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RANK_TOO_HIGH"));
        apiPost("/api/v1/roles", Map.of("name", "SUPER_ADMIN", "rank", 50, "permissionCodes", List.of("USER_READ")), admin)
                .andExpect(status().isConflict());
    }

    @Test
    void customRolesTakeEffectImmediatelyAndAreProtectedWhileInUse() throws Exception {
        Organization org = newOrganization("Auditor Ltd");
        User admin = newUser(org, "admin", "ADMIN");
        User employee = newUser(org, "employee", "EMPLOYEE");
        Session adminSession = login(admin);
        Session employeeSession = login(employee);
        apiGet("/api/v1/audit-logs", employeeSession).andExpect(status().isForbidden());

        JsonNode created = body(apiPost("/api/v1/roles",
                Map.of("name", "AUDITOR", "description", "Reads audit logs", "rank", 30,
                        "permissionCodes", List.of("AUDIT_READ")), adminSession)
                .andExpect(status().isCreated()));
        String roleId = created.path("id").asText();
        apiPut(rolesUrl(employee), Map.of("roleIds", List.of(roleId("EMPLOYEE"), UUID.fromString(roleId))), adminSession)
                .andExpect(status().isOk());

        apiGet("/api/v1/audit-logs", employeeSession).andExpect(status().isOk());

        apiDelete("/api/v1/roles/" + roleId, adminSession)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROLE_IN_USE"));
        apiPut("/api/v1/roles/" + roleId, Map.of("permissionCodes", List.of()), adminSession).andExpect(status().isOk());
        apiGet("/api/v1/audit-logs", employeeSession).andExpect(status().isForbidden());
        assertThat(auditCount(AuditAction.PERMISSION_CHANGED, admin.getId())).isEqualTo(1);
    }

    @Test
    void systemRolesAreImmutable() throws Exception {
        Organization org = newOrganization("Immutable Ltd");
        Session admin = login(newUser(org, "admin", "ADMIN"));
        apiPut("/api/v1/roles/" + roleId("EMPLOYEE"), Map.of("permissionCodes", List.of("USER_READ")), admin)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SYSTEM_ROLE_IMMUTABLE"));
        apiDelete("/api/v1/roles/" + roleId("EMPLOYEE"), admin).andExpect(status().isForbidden());
    }

    @Test
    void theRoleListMarksWhichRolesTheCallerMayHandOut() throws Exception {
        Organization org = newOrganization("List Ltd");
        Session hr = login(newUser(org, "hr", "HR_MANAGER"));

        JsonNode roles = body(apiGet("/api/v1/roles", hr).andExpect(status().isOk()));

        for (JsonNode role : roles) {
            boolean assignable = role.path("assignable").asBoolean();
            switch (role.path("name").asText()) {
                case "MANAGER", "EMPLOYEE" -> assertThat(assignable).isTrue();
                case "SUPER_ADMIN", "ADMIN", "HR_MANAGER" -> assertThat(assignable).isFalse();
                default -> { }
            }
        }
    }
}
