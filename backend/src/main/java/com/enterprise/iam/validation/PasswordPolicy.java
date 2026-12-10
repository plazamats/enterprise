package com.enterprise.iam.validation;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;


public final class PasswordPolicy {

    public static final int MIN_LENGTH = 12;

    public static final int MAX_BYTES = 72;

    private static final Set<String> COMMON = Set.of(
            "password1234", "password12345", "passw0rd1234", "qwertyuiop12", "123456789012",
            "letmein12345", "welcome12345", "admin1234567", "iloveyou1234", "changeme1234");

    private PasswordPolicy() {
    }

    public static List<String> violations(String password) {
        return violations(password, null);
    }

    public static List<String> violations(String password, String email) {
        List<String> problems = new ArrayList<>();
        if (password == null || password.isEmpty()) {
            problems.add("Password is required");
            return problems;
        }
        if (password.codePointCount(0, password.length()) < MIN_LENGTH) {
            problems.add("Password must be at least " + MIN_LENGTH + " characters long");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            problems.add("Password must be at most " + MAX_BYTES + " bytes long");
        }
        boolean upper = false;
        boolean lower = false;
        boolean digit = false;
        boolean symbol = false;
        for (int i = 0; i < password.length(); ) {
            int cp = password.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.isUpperCase(cp)) {
                upper = true;
            } else if (Character.isLowerCase(cp)) {
                lower = true;
            } else if (Character.isDigit(cp)) {
                digit = true;
            } else if (!Character.isWhitespace(cp)) {
                symbol = true;
            }
        }
        if (!upper) {
            problems.add("Password must contain an uppercase letter");
        }
        if (!lower) {
            problems.add("Password must contain a lowercase letter");
        }
        if (!digit) {
            problems.add("Password must contain a digit");
        }
        if (!symbol) {
            problems.add("Password must contain a symbol");
        }
        String lowered = password.toLowerCase(Locale.ROOT);
        if (COMMON.contains(lowered)) {
            problems.add("Password is too common");
        }
        if (email != null && email.contains("@")) {
            String local = email.substring(0, email.indexOf('@')).toLowerCase(Locale.ROOT);
            if (local.length() >= 4 && lowered.contains(local)) {
                problems.add("Password must not contain your email name");
            }
        }
        return problems;
    }
}
