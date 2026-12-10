package com.enterprise.iam.unit;

import static org.assertj.core.api.Assertions.assertThat;

import com.enterprise.iam.validation.PasswordPolicy;
import org.junit.jupiter.api.Test;

class PasswordPolicyTest {

    @Test
    void acceptsAStrongPassword() {
        assertThat(PasswordPolicy.violations("Tr0ub4dor&3xyz!")).isEmpty();
    }

    @Test
    void rejectsShortPasswords() {
        assertThat(PasswordPolicy.violations("Ab1!")).anyMatch(m -> m.contains("at least 12"));
    }

    @Test
    void requiresEveryCharacterClass() {
        assertThat(PasswordPolicy.violations("abcdefghijk1!")).anyMatch(m -> m.contains("uppercase"));
        assertThat(PasswordPolicy.violations("ABCDEFGHIJK1!")).anyMatch(m -> m.contains("lowercase"));
        assertThat(PasswordPolicy.violations("Abcdefghijkl!")).anyMatch(m -> m.contains("digit"));
        assertThat(PasswordPolicy.violations("Abcdefghijk12")).anyMatch(m -> m.contains("symbol"));
    }

    @Test
    void rejectsPasswordsBcryptWouldTruncate() {
        assertThat(PasswordPolicy.violations("Aa1!" + "x".repeat(80))).anyMatch(m -> m.contains("at most 72"));
    }

    @Test
    void rejectsPasswordsContainingTheEmailName() {
        assertThat(PasswordPolicy.violations("Johnsmith!2024xx", "johnsmith@corp.com"))
                .anyMatch(m -> m.contains("email"));
    }

    @Test
    void rejectsEmptyInput() {
        assertThat(PasswordPolicy.violations(null)).isNotEmpty();
        assertThat(PasswordPolicy.violations("")).isNotEmpty();
    }
}
