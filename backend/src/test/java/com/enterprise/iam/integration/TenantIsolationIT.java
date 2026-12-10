package com.enterprise.iam.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.enterprise.iam.domain.Organization;
import com.enterprise.iam.domain.User;
import com.enterprise.iam.domain.UserStatus;
import com.enterprise.iam.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TenantIsolationIT extends AbstractIntegrationTest {

    private Organization orgA;
    private Organization orgB;
    private User adminA;
    private User adminB;
    private User employeeA;
    private User employeeB;
    private Session sessionAdminA;

    @BeforeEach
    void setUp() throws Exception {
        orgA = newOrganization("Tenant A");
        orgB = newOrganization("Tenant B");
        adminA = newUser(orgA, "admin-a", "ADMIN");
        adminB = newUser(orgB, "admin-b", "ADMIN");
        employeeA = newUser(orgA, "emp-a", "EMPLOYEE");
        employeeB = newUser(orgB, "emp-b", "EMPLOYEE");
        sessionAdminA = login(adminA);
    }

    @Test
    void anAdminCannotReadOrChangeUsersOfAnotherOrganization() throws Exception {
        String url = "/api/v1/users/" + employeeB.getId();

        apiGet(url, sessionAdminA).andExpect(status().isNotFound());
        apiPatch(url, Map.of("firstName", "Hijacked"), sessionAdminA).andExpect(status().isNotFound());
        apiPost(url + "/lock", null, sessionAdminA).andExpect(status().isNotFound());
        apiPost(url + "/deactivate", null, sessionAdminA).andExpect(status().isNotFound());
        apiPost(url + "/mfa/reset", null, sessionAdminA).andExpect(status().isNotFound());
        apiPut(url + "/roles", Map.of("roleIds", List.of(roleId("MANAGER"))), sessionAdminA).andExpect(status().isNotFound());
        apiGet(url + "/activity", sessionAdminA).andExpect(status().isNotFound());
        apiDelete(url, sessionAdminA).andExpect(status().isNotFound());

        User untouched = userRepository.findById(employeeB.getId()).orElseThrow();
        assertThat(untouched.getFirstName()).isEqualTo("Test");
        assertThat(untouched.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(untouched.isAdminLocked()).isFalse();
    }

    @Test
    void foreignUsersLookExactlyLikeUsersThatDoNotExist() throws Exception {
        String foreign = apiGet("/api/v1/users/" + employeeB.getId(), sessionAdminA).andReturn().getResponse().getContentAsString();
        String missing = apiGet("/api/v1/users/" + UUID.randomUUID(), sessionAdminA).andReturn().getResponse().getContentAsString();

        assertThat(mapper.readTree(foreign).path("code")).isEqualTo(mapper.readTree(missing).path("code"));
        assertThat(mapper.readTree(foreign).path("detail")).isEqualTo(mapper.readTree(missing).path("detail"));
    }

    @Test
    void userListsNeverContainOtherOrganizations() throws Exception {
        JsonNode page = body(apiGet("/api/v1/users?size=100", sessionAdminA).andExpect(status().isOk()));
        assertThat(page.path("content")).isNotEmpty();
        for (JsonNode user : page.path("content")) {
            assertThat(user.path("organizationId").asText()).isEqualTo(orgA.getId().toString());
        }

        JsonNode filtered = body(apiGet("/api/v1/users?size=100&organizationId=" + orgB.getId(), sessionAdminA)
                .andExpect(status().isOk()));
        for (JsonNode user : filtered.path("content")) {
            assertThat(user.path("organizationId").asText()).isEqualTo(orgA.getId().toString());
        }
    }

    @Test
    void auditLogsAreLimitedToTheCallersOrganization() throws Exception {
        login(adminB);

        JsonNode page = body(apiGet("/api/v1/audit-logs?size=100&organizationId=" + orgB.getId(), sessionAdminA)
                .andExpect(status().isOk()));

        assertThat(page.path("content")).isNotEmpty();
        for (JsonNode entry : page.path("content")) {
            assertThat(entry.path("organizationId").asText()).isEqualTo(orgA.getId().toString());
        }
    }

    @Test
    void organizationEndpointsHideOtherTenants() throws Exception {
        String url = "/api/v1/organizations/" + orgB.getId();
        apiGet(url, sessionAdminA).andExpect(status().isNotFound());
        apiPatch(url, Map.of("name", "Renamed"), sessionAdminA).andExpect(status().isNotFound());
        apiGet(url + "/members", sessionAdminA).andExpect(status().isNotFound());
        apiPost(url + "/suspend", null, sessionAdminA).andExpect(status().isForbidden());

        apiGet("/api/v1/organizations", sessionAdminA)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(orgA.getId().toString()));
        assertThat(organizationRepository.findById(orgB.getId()).orElseThrow().getName()).isEqualTo("Tenant B");
    }

    @Test
    void customRolesOfAnotherOrganizationCannotBeUsed() throws Exception {
        Session sessionAdminB = login(adminB);
        String roleId = body(apiPost("/api/v1/roles",
                Map.of("name", "B_ONLY", "rank", 20, "permissionCodes", List.of("USER_READ")), sessionAdminB)
                .andExpect(status().isCreated())).path("id").asText();

        apiPut("/api/v1/users/" + employeeA.getId() + "/roles", Map.of("roleIds", List.of(roleId)), sessionAdminA)
                .andExpect(status().isNotFound());
        apiPut("/api/v1/roles/" + roleId, Map.of("description", "stolen"), sessionAdminA).andExpect(status().isNotFound());
        apiDelete("/api/v1/roles/" + roleId, sessionAdminA).andExpect(status().isNotFound());

        JsonNode visible = body(apiGet("/api/v1/roles", sessionAdminA));
        for (JsonNode role : visible) {
            assertThat(role.path("name").asText()).isNotEqualTo("B_ONLY");
        }
    }

    @Test
    void accessRequestsOfAnotherOrganizationAreInvisible() throws Exception {
        Session sessionEmployeeB = login(employeeB);
        String requestId = body(apiPost("/api/v1/access-requests",
                Map.of("resourceName", "Payroll", "accessLevel", "READ", "justification", "Quarterly review of payroll"),
                sessionEmployeeB).andExpect(status().isCreated())).path("id").asText();
        User managerA = newUser(orgA, "manager-a", "MANAGER");
        Session sessionManagerA = login(managerA);

        apiGet("/api/v1/access-requests/" + requestId, sessionManagerA).andExpect(status().isNotFound());
        apiPost("/api/v1/access-requests/" + requestId + "/approve", Map.of("comment", "ok"), sessionManagerA)
                .andExpect(status().isNotFound());
        apiPost("/api/v1/access-requests/" + requestId + "/comments", Map.of("body", "hi"), sessionManagerA)
                .andExpect(status().isNotFound());
        JsonNode list = body(apiGet("/api/v1/access-requests?size=100", sessionManagerA).andExpect(status().isOk()));
        for (JsonNode item : list.path("content")) {
            assertThat(item.path("id").asText()).isNotEqualTo(requestId);
        }
    }

    @Test
    void thePlatformSuperAdminIsTheOnlyRoleThatCrossesTenants() throws Exception {
        User superAdmin = newUser(platformOrganization(), "root", "SUPER_ADMIN");
        Session root = login(superAdmin);

        apiGet("/api/v1/users/" + employeeB.getId(), root).andExpect(status().isOk());
        apiGet("/api/v1/organizations/" + orgA.getId(), root).andExpect(status().isOk());
        apiGet("/api/v1/organizations/" + orgB.getId(), root).andExpect(status().isOk());
        apiGet("/api/v1/organizations/" + orgB.getId() + "/members", root)
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void onlyThePlatformSuperAdminCanCreateAndSuspendOrganizations() throws Exception {
        User superAdmin = newUser(platformOrganization(), "root", "SUPER_ADMIN");
        Session root = login(superAdmin);
        String adminEmail = uniqueEmail("founder");

        JsonNode created = body(apiPost("/api/v1/organizations",
                Map.of("name", "Brand New Co", "adminEmail", adminEmail, "adminFirstName", "Fay", "adminLastName", "Under"),
                root).andExpect(status().isCreated()));
        assertThat(notifications.inviteToken(adminEmail)).isNotBlank();

        Session sessionBAdmin = login(adminB);
        apiPost("/api/v1/organizations/" + created.path("id").asText() + "/suspend", null, sessionBAdmin)
                .andExpect(status().isForbidden());

        apiPost("/api/v1/organizations/" + orgB.getId() + "/suspend", null, root)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"));
        apiGet("/api/v1/me", sessionBAdmin).andExpect(status().isUnauthorized());
        apiPost("/api/v1/auth/login", Map.of("email", adminB.getEmail(), "password", PASSWORD), null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));
        apiPost("/api/v1/organizations/" + orgB.getId() + "/activate", null, root).andExpect(status().isOk());
        login(adminB);
    }
}
