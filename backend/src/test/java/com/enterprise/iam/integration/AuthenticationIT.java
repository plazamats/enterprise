package com.enterprise.iam.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.enterprise.iam.domain.AuditAction;
import com.enterprise.iam.domain.Organization;
import com.enterprise.iam.domain.User;
import com.enterprise.iam.domain.UserStatus;
import com.enterprise.iam.support.AbstractIntegrationTest;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AuthenticationIT extends AbstractIntegrationTest {

    private Map<String, Object> registration(String email, String password) {
        return Map.of("email", email, "password", password, "firstName", "Ada", "lastName", "Lovelace",
                "organizationName", "Analytical Engines");
    }

    @Test
    void registerVerifyEmailAndSignIn() throws Exception {
        String email = uniqueEmail("founder");

        apiPost("/api/v1/auth/register", registration(email, PASSWORD), null).andExpect(status().isAccepted());

        apiPost("/api/v1/auth/login", Map.of("email", email, "password", PASSWORD), null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"));

        String token = notifications.verificationToken(email);
        assertThat(token).isNotBlank();
        apiPost("/api/v1/auth/verify-email", Map.of("token", token), null).andExpect(status().isOk());
        apiPost("/api/v1/auth/verify-email", Map.of("token", token), null).andExpect(status().isBadRequest());

        Session session = login(email, PASSWORD);
        apiGet("/api/v1/me", session)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.email").value(email))
                .andExpect(jsonPath("$.user.roles[0].name").value("ADMIN"))
                .andExpect(jsonPath("$.permissions").isArray());
    }

    @Test
    void registeringAnExistingEmailCreatesNothingAndRevealsNothing() throws Exception {
        String email = uniqueEmail("dupe");
        apiPost("/api/v1/auth/register", registration(email, PASSWORD), null).andExpect(status().isAccepted());
        long before = organizationRepository.count();

        apiPost("/api/v1/auth/register", registration(email, PASSWORD), null)
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").exists());

        assertThat(organizationRepository.count()).isEqualTo(before);
        assertThat(notifications.existsNoticeSent(email)).isTrue();
    }

    @Test
    void weakPasswordsAndUnexpectedFieldsAreRejected() throws Exception {
        apiPost("/api/v1/auth/register", registration(uniqueEmail("weak"), "password"), null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").exists());

        Map<String, Object> withExtra = new java.util.HashMap<>(registration(uniqueEmail("extra"), PASSWORD));
        withExtra.put("roles", java.util.List.of("SUPER_ADMIN"));
        apiPost("/api/v1/auth/register", withExtra, null).andExpect(status().isBadRequest());
    }

    @Test
    void wrongPasswordAndUnknownEmailLookTheSame() throws Exception {
        User user = newUser(newOrganization("Acme"), "known", "EMPLOYEE");

        String wrong = apiPost("/api/v1/auth/login", Map.of("email", user.getEmail(), "password", "Wr0ng!Passw0rd#9"), null)
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();
        String unknown = apiPost("/api/v1/auth/login",
                Map.of("email", uniqueEmail("nobody"), "password", "Wr0ng!Passw0rd#9"), null)
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();

        assertThat(mapper.readTree(wrong).path("code").asText()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(mapper.readTree(wrong).path("detail")).isEqualTo(mapper.readTree(unknown).path("detail"));
    }

    @Test
    void repeatedFailedLoginsLockTheAccountEvenForTheCorrectPassword() throws Exception {
        User user = newUser(newOrganization("Lockout Ltd"), "victim", "EMPLOYEE");

        for (int i = 0; i < 5; i++) {
            apiPost("/api/v1/auth/login", Map.of("email", user.getEmail(), "password", "Wr0ng!Passw0rd#9"), null)
                    .andExpect(status().isUnauthorized());
        }

        apiPost("/api/v1/auth/login", Map.of("email", user.getEmail(), "password", PASSWORD), null)
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));

        User reloaded = userRepository.findById(user.getId()).orElseThrow();
        assertThat(reloaded.getLockedUntil()).isAfter(Instant.now());
        assertThat(auditCount(AuditAction.ACCOUNT_LOCKED, user.getId())).isEqualTo(1);
        assertThat(auditCount(AuditAction.LOGIN_FAILURE, user.getId())).isGreaterThanOrEqualTo(5);
        assertThat(notifications.lockedNoticeSent(user.getEmail())).isTrue();
    }

    @Test
    void aSuccessfulLoginResetsTheFailureCounter() throws Exception {
        User user = newUser(newOrganization("Counter Co"), "counter", "EMPLOYEE");
        for (int i = 0; i < 4; i++) {
            apiPost("/api/v1/auth/login", Map.of("email", user.getEmail(), "password", "Wr0ng!Passw0rd#9"), null)
                    .andExpect(status().isUnauthorized());
        }
        login(user);
        for (int i = 0; i < 4; i++) {
            apiPost("/api/v1/auth/login", Map.of("email", user.getEmail(), "password", "Wr0ng!Passw0rd#9"), null)
                    .andExpect(status().isUnauthorized());
        }
        login(user);
    }

    @Test
    void logoutRevokesTheAccessTokenImmediately() throws Exception {
        User user = newUser(newOrganization("Logout Inc"), "leaver", "EMPLOYEE");
        Session session = login(user);
        apiGet("/api/v1/me", session).andExpect(status().isOk());

        cookiePost("/api/v1/auth/logout", session.refreshToken(), true, session).andExpect(status().isNoContent());

        apiGet("/api/v1/me", session).andExpect(status().isUnauthorized());
        assertThat(auditCount(AuditAction.LOGOUT, user.getId())).isGreaterThanOrEqualTo(1);
    }

    @Test
    void logoutRequiresTheAntiCsrfHeader() throws Exception {
        User user = newUser(newOrganization("Csrf Ltd"), "csrf", "EMPLOYEE");
        Session session = login(user);

        cookiePost("/api/v1/auth/logout", session.refreshToken(), false, null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_HEADER_MISSING"));
        apiGet("/api/v1/me", session).andExpect(status().isOk());
    }

    @Test
    void passwordResetEndsEverySessionAndTokensWorkOnce() throws Exception {
        User user = newUser(newOrganization("Reset Ltd"), "forgetful", "EMPLOYEE");
        Session old = login(user);

        apiPost("/api/v1/auth/forgot-password", Map.of("email", user.getEmail()), null).andExpect(status().isAccepted());
        String token = notifications.resetToken(user.getEmail());
        assertThat(token).isNotBlank();

        String newPassword = "N3w!Passw0rd#Better";
        apiPost("/api/v1/auth/reset-password", Map.of("token", token, "newPassword", newPassword), null)
                .andExpect(status().isOk());
        apiPost("/api/v1/auth/reset-password", Map.of("token", token, "newPassword", newPassword), null)
                .andExpect(status().isBadRequest());

        apiGet("/api/v1/me", old).andExpect(status().isUnauthorized());
        cookiePost("/api/v1/auth/refresh", old.refreshToken(), true, null).andExpect(status().isUnauthorized());
        apiPost("/api/v1/auth/login", Map.of("email", user.getEmail(), "password", PASSWORD), null)
                .andExpect(status().isUnauthorized());
        login(user.getEmail(), newPassword);
        assertThat(notifications.changedNoticeSent(user.getEmail())).isTrue();
    }

    @Test
    void forgotPasswordGivesTheSameAnswerForUnknownAddresses() throws Exception {
        String email = uniqueEmail("ghost");
        apiPost("/api/v1/auth/forgot-password", Map.of("email", email), null).andExpect(status().isAccepted());
        assertThat(notifications.resetToken(email)).isNull();
    }

    @Test
    void changingThePasswordKeepsOnlyTheCurrentSession() throws Exception {
        User user = newUser(newOrganization("Change Ltd"), "changer", "EMPLOYEE");
        Session first = login(user);
        Session second = login(user);

        apiPost("/api/v1/auth/change-password",
                Map.of("currentPassword", "Wr0ng!Passw0rd#9", "newPassword", "N3w!Passw0rd#Better"), first)
                .andExpect(status().isBadRequest());
        apiPost("/api/v1/auth/change-password",
                Map.of("currentPassword", PASSWORD, "newPassword", "N3w!Passw0rd#Better"), first)
                .andExpect(status().isNoContent());

        apiGet("/api/v1/me", first).andExpect(status().isOk());
        apiGet("/api/v1/me", second).andExpect(status().isUnauthorized());
    }

    @Test
    void missingMalformedAndTamperedBearerTokensAreRejected() throws Exception {
        User user = newUser(newOrganization("Jwt Ltd"), "jwt", "EMPLOYEE");
        Session session = login(user);

        apiGet("/api/v1/me", null).andExpect(status().isUnauthorized());
        apiGet("/api/v1/me", new Session("not-a-jwt", null, null)).andExpect(status().isUnauthorized());
        String token = session.accessToken();
        String tampered = token.substring(0, token.length() - 4) + (token.endsWith("AAAA") ? "BBBB" : "AAAA");
        apiGet("/api/v1/me", new Session(tampered, null, null)).andExpect(status().isUnauthorized());
        String unsigned = "eyJhbGciOiJub25lIn0.eyJzdWIiOiIxMjMiLCJ1c2UiOiJhY2Nlc3MifQ.";
        apiGet("/api/v1/me", new Session(unsigned, null, null)).andExpect(status().isUnauthorized());
    }

    @Test
    void accountChangesTakeEffectOnTheNextRequestWithoutWaitingForTokenExpiry() throws Exception {
        Organization org = newOrganization("Instant Ltd");
        User user = newUser(org, "instant", "EMPLOYEE");
        Session session = login(user);
        apiGet("/api/v1/me", session).andExpect(status().isOk());

        User stored = userRepository.findById(user.getId()).orElseThrow();
        stored.setStatus(UserStatus.DEACTIVATED);
        userRepository.save(stored);

        apiGet("/api/v1/me", session).andExpect(status().isUnauthorized());
    }

    @Test
    void securityHeadersArePresent() throws Exception {
        apiGet("/api/v1/me", null)
                .andExpect(status().isUnauthorized())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("X-Content-Type-Options", "nosniff"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Referrer-Policy", "no-referrer"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'"));
    }
}
