package com.enterprise.iam.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.enterprise.iam.domain.MfaSetting;
import com.enterprise.iam.domain.User;
import com.enterprise.iam.repository.MfaSettingRepository;
import com.enterprise.iam.security.crypto.Base32;
import com.enterprise.iam.security.crypto.Totp;
import com.enterprise.iam.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class MfaIT extends AbstractIntegrationTest {

    @Autowired
    private MfaSettingRepository mfaSettings;

    private byte[] enroll(Session session) throws Exception {
        JsonNode setup = body(apiPost("/api/v1/mfa/setup", null, session).andExpect(status().isOk()));
        byte[] key = Base32.decode(setup.path("secret").asText());
        assertThat(setup.path("otpauthUri").asText()).startsWith("otpauth://totp/").contains("secret=");
        apiPost("/api/v1/mfa/enable", Map.of("code", Totp.code(key, Totp.stepAt(Instant.now()))), session)
                .andExpect(status().isNoContent());
        return key;
    }

    private String next(byte[] key, int stepsAhead) {
        return Totp.code(key, Totp.stepAt(Instant.now()) + stepsAhead);
    }

    @Test
    void enrollmentThenLoginRequiresASecondFactor() throws Exception {
        User user = newUser(newOrganization("Mfa Ltd"), "mfa", "EMPLOYEE");
        Session session = login(user);

        apiPost("/api/v1/mfa/setup", null, session).andExpect(status().isOk());
        apiPost("/api/v1/mfa/enable", Map.of("code", "000000"), session).andExpect(status().isBadRequest());
        byte[] key = enroll(session);
        apiGet("/api/v1/mfa/status", session).andExpect(jsonPath("$.enabled").value(true));

        JsonNode challenge = body(apiPost("/api/v1/auth/login", Map.of("email", user.getEmail(), "password", PASSWORD), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mfaRequired").value(true))
                .andExpect(jsonPath("$.accessToken").doesNotExist()));
        String mfaToken = challenge.path("mfaToken").asText();

        apiPost("/api/v1/auth/login/mfa", Map.of("mfaToken", mfaToken, "code", "000000"), null)
                .andExpect(status().isUnauthorized());

        String code = next(key, 1);
        apiPost("/api/v1/auth/login/mfa", Map.of("mfaToken", mfaToken, "code", code), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").exists());

        apiPost("/api/v1/auth/login/mfa", Map.of("mfaToken", mfaToken, "code", code), null)
                .andExpect(status().isUnauthorized());
    }

    @Test
    void theSecretIsStoredEncrypted() throws Exception {
        User user = newUser(newOrganization("Cipher Ltd"), "cipher", "EMPLOYEE");
        Session session = login(user);
        JsonNode setup = body(apiPost("/api/v1/mfa/setup", null, session));

        MfaSetting stored = mfaSettings.findByUserId(user.getId()).orElseThrow();

        assertThat(stored.getSecretEncrypted()).isNotEqualTo(setup.path("secret").asText());
        assertThat(stored.getSecretEncrypted()).doesNotContain(setup.path("secret").asText());
    }

    @Test
    void anMfaChallengeTokenIsNotAnAccessToken() throws Exception {
        User user = newUser(newOrganization("Purpose Ltd"), "purpose", "EMPLOYEE");
        enroll(login(user));
        String mfaToken = body(apiPost("/api/v1/auth/login",
                Map.of("email", user.getEmail(), "password", PASSWORD), null)).path("mfaToken").asText();

        apiGet("/api/v1/me", new Session(mfaToken, null, null)).andExpect(status().isUnauthorized());
    }

    @Test
    void guessingCodesLocksTheAccount() throws Exception {
        User user = newUser(newOrganization("Brute Ltd"), "brute", "EMPLOYEE");
        enroll(login(user));
        String mfaToken = body(apiPost("/api/v1/auth/login",
                Map.of("email", user.getEmail(), "password", PASSWORD), null)).path("mfaToken").asText();

        for (int i = 0; i < 5; i++) {
            apiPost("/api/v1/auth/login/mfa", Map.of("mfaToken", mfaToken, "code", "11111" + i), null)
                    .andExpect(status().isUnauthorized());
        }

        apiPost("/api/v1/auth/login/mfa", Map.of("mfaToken", mfaToken, "code", "222222"), null)
                .andExpect(status().isLocked());
    }

    @Test
    void disablingNeedsThePasswordAndAValidCode() throws Exception {
        User user = newUser(newOrganization("Disable Ltd"), "disable", "EMPLOYEE");
        Session session = login(user);
        byte[] key = enroll(session);

        apiPost("/api/v1/mfa/disable", Map.of("password", "Wr0ng!Passw0rd#9", "code", next(key, 1)), session)
                .andExpect(status().isBadRequest());
        apiPost("/api/v1/mfa/disable", Map.of("password", PASSWORD, "code", next(key, 1)), session)
                .andExpect(status().isNoContent());

        apiGet("/api/v1/mfa/status", session).andExpect(jsonPath("$.enabled").value(false));
    }

    @Test
    void anAdministratorCanResetAnEmployeesMfa() throws Exception {
        var org = newOrganization("Reset Mfa Ltd");
        User admin = newUser(org, "admin", "ADMIN");
        User employee = newUser(org, "lostphone", "EMPLOYEE");
        enroll(login(employee));
        Session adminSession = login(admin);

        apiPost("/api/v1/users/" + employee.getId() + "/mfa/reset", null, adminSession).andExpect(status().isNoContent());

        apiPost("/api/v1/auth/login", Map.of("email", employee.getEmail(), "password", PASSWORD), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").exists());
    }

    @Test
    void organizationsCanRequireMfaAndTheBackendEnforcesIt() throws Exception {
        var org = newOrganization("Strict Ltd");
        User admin = newUser(org, "admin", "ADMIN");
        User employee = newUser(org, "worker", "EMPLOYEE");
        Session adminSession = login(admin);
        apiPatch("/api/v1/organizations/" + org.getId(), Map.of("mfaRequired", true), adminSession)
                .andExpect(status().isOk());

        Session workerSession = login(employee);
        apiGet("/api/v1/access-requests/mine", workerSession)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MFA_ENROLLMENT_REQUIRED"));
        apiGet("/api/v1/me", workerSession).andExpect(status().isOk()).andExpect(jsonPath("$.mfaSetupRequired").value(true));

        enroll(workerSession);
        apiGet("/api/v1/access-requests/mine", workerSession).andExpect(status().isOk());
        apiPost("/api/v1/mfa/disable", Map.of("password", PASSWORD, "code", "123456"), workerSession)
                .andExpect(status().isConflict());
    }
}
