package com.enterprise.iam.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;


@ConfigurationProperties(prefix = "app")
public record AppProperties(
        String frontendUrl,
        Cors cors,
        Jwt jwt,
        Refresh refresh,
        Security security,
        Tokens tokens,
        Mail mail,
        OAuth2 oauth2,
        Bootstrap bootstrap,
        RateLimit rateLimit) {

    public record Cors(List<String> allowedOrigins) {
    }

    public record Jwt(String secret, String issuer, Duration accessTtl, Duration mfaTtl) {
    }

    public record Refresh(Duration ttl, String cookieName, boolean secureCookie, String sameSite) {
    }

    public record Security(int maxFailedAttempts, Duration lockDuration, String mfaEncryptionKey,
                           String mfaIssuer, int bcryptStrength) {
    }

    public record Tokens(Duration emailVerificationTtl, Duration passwordResetTtl, Duration inviteTtl) {
    }

    public record Mail(String from) {
    }

    public record OAuth2(Google google) {
        public record Google(boolean enabled, String clientId, String clientSecret) {
        }
    }

    public record Bootstrap(String superAdminEmail, String superAdminPassword,
                            String superAdminFirstName, String superAdminLastName) {
    }

    public record Rule(int limit, Duration window) {
    }

    public record RateLimit(boolean enabled, String store, Rule login, Rule loginPerEmail, Rule register,
                            Rule forgotPassword, Rule refresh, Rule mfa, Rule defaultRule) {
    }
}
