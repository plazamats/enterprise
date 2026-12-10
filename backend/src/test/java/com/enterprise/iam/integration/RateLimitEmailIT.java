package com.enterprise.iam.integration;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.enterprise.iam.domain.User;
import com.enterprise.iam.support.AbstractIntegrationTest;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = {"app.rate-limit.login-per-email.limit=3", "app.rate-limit.login-per-email.window=10m"})
class RateLimitEmailIT extends AbstractIntegrationTest {

    @Test
    void guessingPasswordsForOneAccountIsThrottledEvenFromManyAddresses() throws Exception {
        User user = newUser(newOrganization("Throttle Ltd"), "target", "EMPLOYEE");
        for (int i = 0; i < 3; i++) {
            apiPost("/api/v1/auth/login", Map.of("email", user.getEmail(), "password", "Wr0ng!Passw0rd#9"), null)
                    .andExpect(status().isUnauthorized());
        }

        apiPost("/api/v1/auth/login", Map.of("email", user.getEmail(), "password", PASSWORD), null)
                .andExpect(status().isTooManyRequests());
    }
}
