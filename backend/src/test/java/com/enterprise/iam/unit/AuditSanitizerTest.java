package com.enterprise.iam.unit;

import static org.assertj.core.api.Assertions.assertThat;

import com.enterprise.iam.service.AuditSanitizer;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AuditSanitizerTest {

    @Test
    void dropsAnythingThatLooksLikeASecret() {
        Map<String, Object> input = new HashMap<>();
        input.put("password", "hunter2");
        input.put("newPassword", "hunter3");
        input.put("accessToken", "eyJ...");
        input.put("refresh_token", "abc");
        input.put("Authorization", "Bearer abc");
        input.put("clientSecret", "s");
        input.put("mfaCode", "123456");
        input.put("passwordHash", "$2a$...");
        input.put("reason", "BAD_PASSWORD");
        input.put("attempts", 3);

        Map<String, Object> clean = AuditSanitizer.sanitize(input);

        assertThat(clean).containsOnlyKeys("reason", "attempts");
        assertThat(clean.get("attempts")).isEqualTo(3);
    }

    @Test
    void truncatesLongValuesAndSkipsNulls() {
        Map<String, Object> input = new HashMap<>();
        input.put("note", "x".repeat(2000));
        input.put("missing", null);

        Map<String, Object> clean = AuditSanitizer.sanitize(input);

        assertThat(clean).containsOnlyKeys("note");
        assertThat((String) clean.get("note")).hasSize(500);
    }

    @Test
    void handlesNull() {
        assertThat(AuditSanitizer.sanitize(null)).isEmpty();
    }
}
