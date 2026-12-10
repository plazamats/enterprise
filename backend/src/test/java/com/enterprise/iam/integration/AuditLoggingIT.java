package com.enterprise.iam.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.enterprise.iam.domain.AuditAction;
import com.enterprise.iam.domain.AuditLog;
import com.enterprise.iam.domain.Organization;
import com.enterprise.iam.domain.User;
import com.enterprise.iam.repository.AuditLogSpecifications;
import com.enterprise.iam.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class AuditLoggingIT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void loginsAreRecordedAndNoSecretEverReachesTheLog() throws Exception {
        Organization org = newOrganization("Audit Ltd");
        User admin = newUser(org, "admin", "ADMIN");
        User user = newUser(org, "audited", "EMPLOYEE");
        String wrongPassword = "Wr0ng!SecretGuess#77";

        apiPost("/api/v1/auth/login", Map.of("email", user.getEmail(), "password", wrongPassword), null)
                .andExpect(status().isUnauthorized());
        Session session = login(user);
        cookiePost("/api/v1/auth/logout", session.refreshToken(), true, session).andExpect(status().isNoContent());

        assertThat(auditCount(AuditAction.LOGIN_FAILURE, user.getId())).isEqualTo(1);
        assertThat(auditCount(AuditAction.LOGIN_SUCCESS, user.getId())).isEqualTo(1);
        assertThat(auditCount(AuditAction.LOGOUT, user.getId())).isGreaterThanOrEqualTo(1);

        List<AuditLog> logs = auditLogRepository.findAll(AuditLogSpecifications.inOrganization(org.getId()));
        assertThat(logs).isNotEmpty();
        for (AuditLog log : logs) {
            assertThat(log.getOrganizationId()).isEqualTo(org.getId());
            assertThat(log.getCreatedAt()).isNotNull();
            String everything = String.valueOf(log.getMetadata()) + log.getEntityId() + log.getUserAgent();
            assertThat(everything).doesNotContain(wrongPassword).doesNotContain(PASSWORD)
                    .doesNotContain(session.accessToken()).doesNotContain(session.refreshToken());
        }
        assertThat(logs).extracting(AuditLog::getActorUserId).doesNotContain(admin.getId());
    }

    @Test
    void securityRelevantAdministrativeActionsAreRecordedWithTheActorAndOrganization() throws Exception {
        Organization org = newOrganization("Admin Audit Ltd");
        User admin = newUser(org, "admin", "ADMIN");
        User employee = newUser(org, "employee", "EMPLOYEE");
        Session session = login(admin);

        apiPut("/api/v1/users/" + employee.getId() + "/roles", Map.of("roleIds", List.of(roleId("MANAGER"))), session)
                .andExpect(status().isOk());
        apiPost("/api/v1/users/" + employee.getId() + "/lock", null, session).andExpect(status().isOk());
        apiPost("/api/v1/users/" + employee.getId() + "/unlock", null, session).andExpect(status().isOk());

        List<AuditLog> assigned = auditLogRepository.findAll(AuditLogSpecifications.hasAction(AuditAction.ROLE_ASSIGNED)
                .and(AuditLogSpecifications.byActor(admin.getId())));
        assertThat(assigned).hasSize(1);
        AuditLog entry = assigned.get(0);
        assertThat(entry.getOrganizationId()).isEqualTo(org.getId());
        assertThat(entry.getEntityId()).isEqualTo(employee.getId().toString());
        assertThat(String.valueOf(entry.getMetadata().get("added"))).contains("MANAGER");
        assertThat(String.valueOf(entry.getMetadata().get("removed"))).contains("EMPLOYEE");
        assertThat(auditCount(AuditAction.ACCOUNT_LOCKED, admin.getId())).isEqualTo(1);
        assertThat(auditCount(AuditAction.ACCOUNT_UNLOCKED, admin.getId())).isEqualTo(1);
    }

    @Test
    void passwordChangesAndLockoutsAreRecorded() throws Exception {
        Organization org = newOrganization("Password Audit Ltd");
        User user = newUser(org, "changer", "EMPLOYEE");
        Session session = login(user);
        apiPost("/api/v1/auth/change-password",
                Map.of("currentPassword", PASSWORD, "newPassword", "N3w!Passw0rd#Better"), session)
                .andExpect(status().isNoContent());
        assertThat(auditCount(AuditAction.PASSWORD_CHANGED, user.getId())).isEqualTo(1);

        for (int i = 0; i < 5; i++) {
            apiPost("/api/v1/auth/login", Map.of("email", user.getEmail(), "password", "Wr0ng!Passw0rd#9"), null)
                    .andExpect(status().isUnauthorized());
        }
        assertThat(auditCount(AuditAction.ACCOUNT_LOCKED, user.getId())).isEqualTo(1);
    }

    @Test
    void theAuditApiFiltersByActionAndOutcome() throws Exception {
        Organization org = newOrganization("Filter Ltd");
        User admin = newUser(org, "admin", "ADMIN");
        User user = newUser(org, "filtered", "EMPLOYEE");
        apiPost("/api/v1/auth/login", Map.of("email", user.getEmail(), "password", "Wr0ng!Passw0rd#9"), null)
                .andExpect(status().isUnauthorized());
        login(user);
        Session session = login(admin);

        JsonNode failures = body(apiGet("/api/v1/audit-logs?action=LOGIN_FAILURE&outcome=FAILURE&size=50", session)
                .andExpect(status().isOk()));
        assertThat(failures.path("content")).isNotEmpty();
        for (JsonNode entry : failures.path("content")) {
            assertThat(entry.path("action").asText()).isEqualTo("LOGIN_FAILURE");
            assertThat(entry.path("outcome").asText()).isEqualTo("FAILURE");
        }

        apiGet("/api/v1/audit-logs?action=NOT_AN_ACTION", session).andExpect(status().isBadRequest());
        apiGet("/api/v1/audit-logs?from=2999-01-01T00:00:00Z", session)
                .andExpect(status().isOk());
        JsonNode future = body(apiGet("/api/v1/audit-logs?from=2999-01-01T00:00:00Z", session));
        assertThat(future.path("totalElements").asInt()).isZero();
    }

    @Test
    void auditRowsCannotBeAlteredOrDeletedEvenWithDirectDatabaseAccess() throws Exception {
        Organization org = newOrganization("Immutable Audit Ltd");
        login(newUser(org, "someone", "EMPLOYEE"));

        assertThatThrownBy(() -> jdbc.update("update audit_logs set action = 'LOGIN_FAILURE'"))
                .hasMessageContaining("append only");
        assertThatThrownBy(() -> jdbc.update("delete from audit_logs")).hasMessageContaining("append only");
    }

    @Test
    void theDashboardSummarizesTheOrganization() throws Exception {
        Organization org = newOrganization("Dashboard Ltd");
        User admin = newUser(org, "admin", "ADMIN");
        User locked = newUser(org, "locked", "EMPLOYEE");
        newUser(org, "plain", "EMPLOYEE");
        Session session = login(admin);
        apiPost("/api/v1/users/" + locked.getId() + "/lock", null, session).andExpect(status().isOk());
        apiPost("/api/v1/auth/login", Map.of("email", locked.getEmail(), "password", "Wr0ng!Passw0rd#9"), null)
                .andExpect(status().isLocked());

        JsonNode dashboard = body(apiGet("/api/v1/dashboard", session).andExpect(status().isOk()));

        assertThat(dashboard.path("scope").asText()).isEqualTo("ORGANIZATION");
        assertThat(dashboard.path("totalUsers").asInt()).isEqualTo(3);
        assertThat(dashboard.path("activeUsers").asInt()).isEqualTo(2);
        assertThat(dashboard.path("lockedAccounts").asInt()).isEqualTo(1);
        assertThat(dashboard.path("totalOrganizations").asInt()).isEqualTo(1);
        assertThat(dashboard.path("loginActivity")).hasSize(14);
        assertThat(dashboard.path("canViewSecurityEvents").asBoolean()).isTrue();
        assertThat(dashboard.path("loginActivity").get(13).path("successful").asInt()).isGreaterThanOrEqualTo(1);
    }
}
