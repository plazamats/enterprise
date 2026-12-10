package com.enterprise.iam.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.enterprise.iam.domain.AuditAction;
import com.enterprise.iam.domain.Organization;
import com.enterprise.iam.domain.User;
import com.enterprise.iam.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AccessRequestIT extends AbstractIntegrationTest {

    private User employee;
    private User colleague;
    private User manager;
    private Session employeeSession;
    private Session colleagueSession;
    private Session managerSession;

    @BeforeEach
    void setUp() throws Exception {
        Organization org = newOrganization("Requests Ltd");
        employee = newUser(org, "employee", "EMPLOYEE");
        colleague = newUser(org, "colleague", "EMPLOYEE");
        manager = newUser(org, "manager", "MANAGER");
        employeeSession = login(employee);
        colleagueSession = login(colleague);
        managerSession = login(manager);
    }

    private String createRequest(Session session) throws Exception {
        return body(apiPost("/api/v1/access-requests",
                Map.of("resourceName", "Finance share", "accessLevel", "WRITE",
                        "justification", "Needed to close the quarter"), session)
                .andExpect(status().isCreated())).path("id").asText();
    }

    @Test
    void requestApprovalAndHistory() throws Exception {
        String id = createRequest(employeeSession);

        apiGet("/api/v1/access-requests/mine", employeeSession)
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(id));
        apiPost("/api/v1/access-requests/" + id + "/comments", Map.of("body", "Can you add details?"), managerSession)
                .andExpect(status().isOk());
        apiPost("/api/v1/access-requests/" + id + "/approve", Map.of("comment", "Approved for 30 days"), managerSession)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.reviewer.id").value(manager.getId().toString()));

        JsonNode detail = body(apiGet("/api/v1/access-requests/" + id, employeeSession).andExpect(status().isOk()));
        assertThat(detail.path("history").findValuesAsText("type")).containsExactly("CREATED", "COMMENT", "APPROVED");
        assertThat(auditCount(AuditAction.ACCESS_REQUEST_CREATED, employee.getId())).isEqualTo(1);
        assertThat(auditCount(AuditAction.ACCESS_REQUEST_APPROVED, manager.getId())).isEqualTo(1);
    }

    @Test
    void rejectionNeedsAReasonAndDecisionsAreFinal() throws Exception {
        String id = createRequest(employeeSession);

        apiPost("/api/v1/access-requests/" + id + "/reject", Map.of(), managerSession).andExpect(status().isBadRequest());
        apiPost("/api/v1/access-requests/" + id + "/reject", Map.of("comment", "Not justified"), managerSession)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REJECTED"));
        apiPost("/api/v1/access-requests/" + id + "/approve", Map.of("comment", "changed my mind"), managerSession)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REQUEST_NOT_PENDING"));
    }

    @Test
    void nobodyCanDecideTheirOwnRequest() throws Exception {
        String id = createRequest(managerSession);

        apiPost("/api/v1/access-requests/" + id + "/approve", Map.of("comment", "me, myself"), managerSession)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SELF_APPROVAL_FORBIDDEN"));
    }

    @Test
    void employeesCannotDecideRequests() throws Exception {
        String id = createRequest(employeeSession);
        apiPost("/api/v1/access-requests/" + id + "/approve", Map.of("comment", "sure"), colleagueSession)
                .andExpect(status().isForbidden());
    }

    @Test
    void changingTheIdInTheUrlDoesNotRevealSomeoneElsesRequest() throws Exception {
        String id = createRequest(employeeSession);

        apiGet("/api/v1/access-requests/" + id, colleagueSession).andExpect(status().isNotFound());
        apiPost("/api/v1/access-requests/" + id + "/comments", Map.of("body", "nosy"), colleagueSession)
                .andExpect(status().isNotFound());
        apiPost("/api/v1/access-requests/" + id + "/cancel", null, colleagueSession).andExpect(status().isNotFound());

        apiGet("/api/v1/access-requests/mine", colleagueSession)
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        apiGet("/api/v1/access-requests/" + id, managerSession).andExpect(status().isOk());
    }

    @Test
    void onlyTheRequesterCanCancelAndOnlyWhilePending() throws Exception {
        String id = createRequest(employeeSession);

        apiPost("/api/v1/access-requests/" + id + "/cancel", null, managerSession)
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("NOT_REQUESTER"));
        apiPost("/api/v1/access-requests/" + id + "/cancel", null, employeeSession)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        apiPost("/api/v1/access-requests/" + id + "/approve", Map.of("comment", "late"), managerSession)
                .andExpect(status().isConflict());
    }

    @Test
    void theReviewQueueCanBeFilteredByStatus() throws Exception {
        String pending = createRequest(employeeSession);
        String approved = createRequest(colleagueSession);
        apiPost("/api/v1/access-requests/" + approved + "/approve", Map.of(), managerSession).andExpect(status().isOk());

        JsonNode queue = body(apiGet("/api/v1/access-requests?status=PENDING&size=100", managerSession)
                .andExpect(status().isOk()));

        assertThat(queue.path("content").findValuesAsText("id")).contains(pending).doesNotContain(approved);
    }

    @Test
    void requestsAreValidated() throws Exception {
        apiPost("/api/v1/access-requests",
                Map.of("resourceName", "Finance", "accessLevel", "WRITE", "justification", "short"), employeeSession)
                .andExpect(status().isBadRequest());
        apiPost("/api/v1/access-requests",
                Map.of("resourceName", "Finance", "accessLevel", "GOD_MODE", "justification", "Long enough reason"),
                employeeSession).andExpect(status().isBadRequest());
        apiPost("/api/v1/access-requests",
                Map.of("resourceName", "Finance", "accessLevel", "READ", "justification", "Long enough reason",
                        "status", "APPROVED"), employeeSession).andExpect(status().isBadRequest());
    }
}
