package com.enterprise.iam.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.enterprise.iam.domain.AuditAction;
import com.enterprise.iam.domain.User;
import com.enterprise.iam.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

class RefreshTokenIT extends AbstractIntegrationTest {

    private Session refresh(String refreshToken) throws Exception {
        MvcResult result = cookiePost("/api/v1/auth/refresh", refreshToken, true, null)
                .andExpect(status().isOk()).andReturn();
        JsonNode json = mapper.readTree(result.getResponse().getContentAsString());
        return new Session(json.path("accessToken").asText(), refreshCookie(result), null);
    }

    @Test
    void everyRefreshRotatesTheTokenAndTheOldOneStopsWorking() throws Exception {
        User user = newUser(newOrganization("Rotation Ltd"), "rotator", "EMPLOYEE");
        Session first = login(user);

        Session second = refresh(first.refreshToken());

        assertThat(second.refreshToken()).isNotEqualTo(first.refreshToken());
        assertThat(second.accessToken()).isNotEqualTo(first.accessToken());
        apiGet("/api/v1/me", second).andExpect(status().isOk());
        refresh(second.refreshToken());
    }

    @Test
    void replayingARotatedTokenRevokesTheWholeSession() throws Exception {
        User user = newUser(newOrganization("Replay Ltd"), "victim", "EMPLOYEE");
        Session first = login(user);
        Session second = refresh(first.refreshToken());

        cookiePost("/api/v1/auth/refresh", first.refreshToken(), true, null).andExpect(status().isUnauthorized());

        cookiePost("/api/v1/auth/refresh", second.refreshToken(), true, null).andExpect(status().isUnauthorized());
        apiGet("/api/v1/me", second).andExpect(status().isUnauthorized());
        assertThat(auditCount(AuditAction.REFRESH_TOKEN_REUSE_DETECTED, user.getId())).isEqualTo(1);
    }

    @Test
    void aRefreshTokenCannotBeReusedAfterLogout() throws Exception {
        User user = newUser(newOrganization("Revoked Ltd"), "leaver", "EMPLOYEE");
        Session session = login(user);

        cookiePost("/api/v1/auth/logout", session.refreshToken(), true, null).andExpect(status().isNoContent());

        cookiePost("/api/v1/auth/refresh", session.refreshToken(), true, null).andExpect(status().isUnauthorized());
    }

    @Test
    void refreshNeedsTheCookieTheHeaderAndAGenuineToken() throws Exception {
        cookiePost("/api/v1/auth/refresh", null, true, null).andExpect(status().isUnauthorized());
        cookiePost("/api/v1/auth/refresh", "made-up-token-value", true, null).andExpect(status().isUnauthorized());

        User user = newUser(newOrganization("Header Ltd"), "header", "EMPLOYEE");
        Session session = login(user);
        cookiePost("/api/v1/auth/refresh", session.refreshToken(), false, null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_HEADER_MISSING"));
    }

    @Test
    void theRefreshCookieIsHttpOnlyAndScopedToTheAuthPath() throws Exception {
        User user = newUser(newOrganization("Cookie Ltd"), "cookie", "EMPLOYEE");
        MvcResult result = apiPost("/api/v1/auth/login",
                java.util.Map.of("email", user.getEmail(), "password", PASSWORD), null).andReturn();

        String header = result.getResponse().getHeaders("Set-Cookie").stream()
                .filter(h -> h.startsWith("iam_refresh=")).findFirst().orElseThrow();

        assertThat(header).contains("HttpOnly").contains("SameSite=Strict").contains("Path=/api/v1/auth");
        assertThat(result.getResponse().getContentAsString()).doesNotContain(refreshCookie(result));
    }

    @Test
    void usersSeeAndRevokeTheirOwnSessions() throws Exception {
        User user = newUser(newOrganization("Sessions Ltd"), "multi", "EMPLOYEE");
        Session laptop = login(user);
        Session phone = login(user);

        JsonNode sessions = body(apiGet("/api/v1/auth/sessions", laptop).andExpect(status().isOk()));
        assertThat(sessions).hasSize(2);
        long current = 0;
        String otherId = null;
        for (JsonNode node : sessions) {
            if (node.path("current").asBoolean()) {
                current++;
            } else {
                otherId = node.path("id").asText();
            }
        }
        assertThat(current).isEqualTo(1);

        apiDelete("/api/v1/auth/sessions/" + otherId, laptop).andExpect(status().isNoContent());

        apiGet("/api/v1/me", phone).andExpect(status().isUnauthorized());
        cookiePost("/api/v1/auth/refresh", phone.refreshToken(), true, null).andExpect(status().isUnauthorized());
        apiGet("/api/v1/me", laptop).andExpect(status().isOk());
    }

    @Test
    void aSessionIdOfAnotherUserCannotBeRevoked() throws Exception {
        var org = newOrganization("Idor Ltd");
        User alice = newUser(org, "alice", "EMPLOYEE");
        User bob = newUser(org, "bob", "EMPLOYEE");
        Session aliceSession = login(alice);
        Session bobSession = login(bob);
        String bobSessionId = body(apiGet("/api/v1/auth/sessions", bobSession)).get(0).path("id").asText();

        apiDelete("/api/v1/auth/sessions/" + bobSessionId, aliceSession).andExpect(status().isNotFound());

        apiGet("/api/v1/me", bobSession).andExpect(status().isOk());
    }

    @Test
    void logoutEverywhereEndsAllSessions() throws Exception {
        User user = newUser(newOrganization("Everywhere Ltd"), "everywhere", "EMPLOYEE");
        Session one = login(user);
        Session two = login(user);

        apiPost("/api/v1/auth/logout-all", null, one).andExpect(status().isNoContent());

        apiGet("/api/v1/me", one).andExpect(status().isUnauthorized());
        apiGet("/api/v1/me", two).andExpect(status().isUnauthorized());
    }
}
