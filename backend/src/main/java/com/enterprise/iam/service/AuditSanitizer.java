package com.enterprise.iam.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;


public final class AuditSanitizer {

    private static final List<String> SENSITIVE = List.of(
            "password", "token", "secret", "authorization", "cookie", "hash", "otp", "code", "credential", "apikey");
    private static final int MAX_VALUE_LENGTH = 500;

    private AuditSanitizer() {
    }

    public static Map<String, Object> sanitize(Map<String, Object> metadata) {
        Map<String, Object> clean = new LinkedHashMap<>();
        if (metadata == null) {
            return clean;
        }
        for (Map.Entry<String, Object> entry : metadata.entrySet()) {
            String key = entry.getKey();
            if (key == null || isSensitive(key) || entry.getValue() == null) {
                continue;
            }
            Object value = entry.getValue();
            if (value instanceof Number || value instanceof Boolean) {
                clean.put(key, value);
            } else {
                String text = String.valueOf(value);
                clean.put(key, text.length() > MAX_VALUE_LENGTH ? text.substring(0, MAX_VALUE_LENGTH) : text);
            }
        }
        return clean;
    }

    static boolean isSensitive(String key) {
        String lowered = key.toLowerCase(Locale.ROOT).replace("_", "").replace("-", "");
        return SENSITIVE.stream().anyMatch(lowered::contains);
    }
}
