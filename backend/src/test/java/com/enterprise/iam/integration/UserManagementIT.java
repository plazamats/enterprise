package com.enterprise.iam.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.enterprise.iam.domain.AuditAction;
import com.enterprise.iam.domain.Organization;
import com.enterprise.iam.domain.User;
import com.enterprise.iam.domain.UserStatus;
import com.enterprise.iam.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UserManagementIT extends AbstractIntegrationTest {

    private Organization org;
    private User admin;
    private Session adminSession;

    @BeforeEach
    void setUp() throws Exception {
        org = newOrganization("Users Ltd");
        admin = newUser(org, "admin", "ADMIN");
        adminSession = login(admin);
    }

    @Test
    void anInvitedUserSetsAPasswordFromTheEmailedLinkAndSignsIn() throws Exception {
        String email = uniqueEmail("invitee");

        JsonNode created = body(apiPost("/api/v1/users",
                Map.of("email", email, "firstName", "Ines", "lastName", "Invited", "department", "Finance",
                        "jobTitle", "Analyst"), adminSession)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_VERIFICATION"))
                .andExpect(jsonPath("$.roles[0].name").value("EMPLOYEE")));
        assertThat(created.path("organizationId").asText()).isEqualTo(org.getId().toString());

        String token = notifications.inviteToken(email);
        assertThat(token).isNotBlank();
        apiPost("/api/v1/auth/reset-password", Map.of("token", token, "newPassword", "Inv1ted!Passw0rd#"), null)
                .andExpect(status().isOk());

        login(email, "Inv1ted!Passw0rd#");
        apiGet("/api/v1/users/" + created.path("id").asText(), adminSession)
                .andExpect(jsonPath("$.status").value("ACTIVE")).andExpect(jsonPath("$.emailVerified").value(true));
        assertThat(auditCount(AuditAction.USER_CREATED, admin.getId())).isEqualTo(1);
    }

    @Test
    void duplicateEmailsAndWrongDomainsAreRejected() throws Exception {
        User existing = newUser(org, "existing", "EMPLOYEE");
        apiPost("/api/v1/users", Map.of("email", existing.getEmail().toUpperCase(), "firstName", "A", "lastName", "B"), adminSession)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));

        apiPatch("/api/v1/organizations/" + org.getId(), Map.of("allowedEmailDomain", "corp.example"), adminSession)
                .andExpect(status().isOk());
        apiPost("/api/v1/users", Map.of("email", uniqueEmail("outsider"), "firstName", "A", "lastName", "B"), adminSession)
                .andExpect(status().isBadRequest());
        apiPost("/api/v1/users", Map.of("email", "insider@corp.example", "firstName", "A", "lastName", "B"), adminSession)
                .andExpect(status().isCreated());
    }

    @Test
    void searchFilterAndPaginate() throws Exception {
        User alice = newUser(org, "alicezz", "EMPLOYEE");
        newUser(org, "bobzz", "EMPLOYEE");
        User carol = newUser(org, "manager", "MANAGER");
        apiPost("/api/v1/users/" + alice.getId() + "/deactivate", null, adminSession).andExpect(status().isOk());

        apiGet("/api/v1/users?q=alicezz", adminSession)
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        apiGet("/api/v1/users?status=DEACTIVATED", adminSession)
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(alice.getId().toString()));
        apiGet("/api/v1/users?roleId=" + roleId("MANAGER"), adminSession)
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(carol.getId().toString()));
        JsonNode firstPage = body(apiGet("/api/v1/users?size=2&page=0&sortBy=email&direction=asc", adminSession)
                .andExpect(jsonPath("$.content.length()").value(2)));
        assertThat(firstPage.path("totalElements").asInt()).isGreaterThanOrEqualTo(4);
        assertThat(firstPage.path("totalPages").asInt()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void searchTreatsWildcardsAsPlainTextAndIgnoresUnknownSortFields() throws Exception {
        newUser(org, "plain", "EMPLOYEE");

        apiGet("/api/v1/users?q=%25", adminSession).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        apiGet("/api/v1/users?q=_____", adminSession).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        apiGet("/api/v1/users?q=' OR '1'='1", adminSession).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        apiGet("/api/v1/users?sortBy=passwordHash", adminSession).andExpect(status().isOk());
        apiGet("/api/v1/users?status=NOT_A_STATUS", adminSession).andExpect(status().isBadRequest());
        apiGet("/api/v1/users?size=100000", adminSession).andExpect(status().isOk()).andExpect(jsonPath("$.size").value(100));
    }

    @Test
    void massAssignmentIsRejected() throws Exception {
        User target = newUser(org, "target", "EMPLOYEE");
        String url = "/api/v1/users/" + target.getId();

        apiPatch(url, Map.of("organizationId", newOrganization("Other").getId().toString()), adminSession).andExpect(status().isBadRequest());
        apiPatch(url, Map.of("status", "ACTIVE"), adminSession).andExpect(status().isBadRequest());
        apiPatch(url, Map.of("roles", List.of("SUPER_ADMIN")), adminSession).andExpect(status().isBadRequest());
        apiPatch(url, Map.of("passwordHash", "$2a$12$abcdefghijklmnopqrstuv"), adminSession).andExpect(status().isBadRequest());
        apiPatch(url, Map.of("emailVerified", true, "adminLocked", false, "failedLoginAttempts", 0), adminSession)
                .andExpect(status().isBadRequest());
        apiPost("/api/v1/users", Map.of("email", uniqueEmail("mass"), "firstName", "A", "lastName", "B",
                "organizationId", newOrganization("Another").getId().toString()), adminSession).andExpect(status().isBadRequest());
        apiPatch("/api/v1/me", Map.of("firstName", "A", "lastName", "B", "roles", List.of("SUPER_ADMIN")), adminSession)
                .andExpect(status().isBadRequest());

        apiPatch(url, Map.of("firstName", "Renamed"), adminSession)
                .andExpect(status().isOk()).andExpect(jsonPath("$.firstName").value("Renamed"));
        User reloaded = reload(target).get(0);
        assertThat(reloaded.getOrganization().getId()).isEqualTo(org.getId());
        assertThat(reloaded.getRoles()).extracting(r -> r.getName()).containsExactly("EMPLOYEE");
    }

    @Test
    void lockingAnAccountStopsExistingSessionsAndNewLogins() throws Exception {
        User target = newUser(org, "lockme", "EMPLOYEE");
        Session targetSession = login(target);

        apiPost("/api/v1/users/" + target.getId() + "/lock", null, adminSession)
                .andExpect(status().isOk()).andExpect(jsonPath("$.locked").value(true));

        apiGet("/api/v1/me", targetSession).andExpect(status().isUnauthorized());
        cookiePost("/api/v1/auth/refresh", targetSession.refreshToken(), true, null).andExpect(status().isUnauthorized());
        apiPost("/api/v1/auth/login", Map.of("email", target.getEmail(), "password", PASSWORD), null)
                .andExpect(status().isLocked());

        apiPost("/api/v1/users/" + target.getId() + "/unlock", null, adminSession).andExpect(status().isOk());
        login(target);
        assertThat(auditCount(AuditAction.ACCOUNT_UNLOCKED, admin.getId())).isEqualTo(1);
    }

    @Test
    void deactivationBlocksAccessUntilReactivated() throws Exception {
        User target = newUser(org, "deactivate", "EMPLOYEE");
        Session targetSession = login(target);

        apiPost("/api/v1/users/" + target.getId() + "/deactivate", null, adminSession)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DEACTIVATED"));

        apiGet("/api/v1/me", targetSession).andExpect(status().isUnauthorized());
        apiPost("/api/v1/auth/login", Map.of("email", target.getEmail(), "password", PASSWORD), null)
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));

        apiPost("/api/v1/users/" + target.getId() + "/activate", null, adminSession)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
        login(target);
    }

    @Test
    void deletingAUserRemovesPersonalDataAndAccessButKeepsTheAuditTrail() throws Exception {
        User target = newUser(org, "delete", "EMPLOYEE");
        String originalEmail = target.getEmail();
        Session targetSession = login(target);

        apiDelete("/api/v1/users/" + target.getId(), adminSession).andExpect(status().isNoContent());

        apiGet("/api/v1/users/" + target.getId(), adminSession).andExpect(status().isNotFound());
        apiGet("/api/v1/me", targetSession).andExpect(status().isUnauthorized());
        apiPost("/api/v1/auth/login", Map.of("email", originalEmail, "password", PASSWORD), null)
                .andExpect(status().isUnauthorized());
        User stored = reload(target).get(0);
        assertThat(stored.getStatus()).isEqualTo(UserStatus.DELETED);
        assertThat(stored.getEmail()).doesNotContain(originalEmail).endsWith("@deleted.invalid");
        assertThat(stored.getPasswordHash()).isNull();
        assertThat(stored.getRoles()).isEmpty();
        assertThat(auditCount(AuditAction.USER_DELETED, admin.getId())).isEqualTo(1);
        assertThat(auditCount(AuditAction.LOGIN_SUCCESS, target.getId())).isGreaterThanOrEqualTo(1);
    }

    @Test
    void administratorsCannotLockDeactivateOrDeleteThemselves() throws Exception {
        String self = "/api/v1/users/" + admin.getId();
        apiPost(self + "/lock", null, adminSession).andExpect(status().isForbidden());
        apiPost(self + "/deactivate", null, adminSession).andExpect(status().isForbidden());
        apiDelete(self, adminSession).andExpect(status().isForbidden());
        apiGet("/api/v1/me", adminSession).andExpect(status().isOk());
    }

    @Test
    void userActivityShowsWhatTheUserDid() throws Exception {
        User target = newUser(org, "active", "EMPLOYEE");
        login(target);

        JsonNode activity = body(apiGet("/api/v1/users/" + target.getId() + "/activity", adminSession)
                .andExpect(status().isOk()));

        assertThat(activity.path("content").findValuesAsText("action")).contains("LOGIN_SUCCESS");
    }

    @Test
    void profileUpdatesOnlyChangeTheCallersOwnName() throws Exception {
        User user = newUser(org, "self", "EMPLOYEE");
        Session session = login(user);

        apiPatch("/api/v1/me", Map.of("firstName", "Sam", "lastName", "Self"), session)
                .andExpect(status().isOk()).andExpect(jsonPath("$.user.fullName").value("Sam Self"));
    }
}
