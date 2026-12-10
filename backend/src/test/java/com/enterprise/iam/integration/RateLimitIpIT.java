package com.enterprise.iam.integration;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.enterprise.iam.support.AbstractIntegrationTest;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = {"app.rate-limit.login.limit=3", "app.rate-limit.login.window=10m"})
class RateLimitIpIT extends AbstractIntegrationTest {

    @Test
    void tooManyLoginAttemptsFromOneAddressAreThrottled() throws Exception {
        for (int i = 0; i < 3; i++) {
            apiPost("/api/v1/auth/login", Map.of("email", uniqueEmail("nobody"), "password", "Wr0ng!Passw0rd#9"), null)
                    .andExpect(status().isUnauthorized());
        }

        apiPost("/api/v1/auth/login", Map.of("email", uniqueEmail("nobody"), "password", "Wr0ng!Passw0rd#9"), null)
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
    }
}
