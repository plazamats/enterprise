package com.enterprise.iam.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.enterprise.iam.security.JwtService;
import io.jsonwebtoken.JwtException;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-that-is-comfortably-longer-than-32-bytes";

    private JwtService service() {
        return new JwtService(SECRET, "iam-test", Duration.ofMinutes(15), Duration.ofMinutes(5));
    }

    @Test
    void roundTripsAnAccessToken() {
        UUID user = UUID.randomUUID();
        UUID session = UUID.randomUUID();
        JwtService.IssuedToken issued = service().createAccessToken(user, UUID.randomUUID(), session);

        JwtService.AccessClaims claims = service().parseAccessToken(issued.token());

        assertThat(claims.userId()).isEqualTo(user);
        assertThat(claims.sessionId()).isEqualTo(session);
        assertThat(claims.jti()).isEqualTo(issued.jti());
    }

    @Test
    void anMfaChallengeTokenIsNeverAnAccessToken() {
        String mfaToken = service().createMfaToken(UUID.randomUUID()).token();
        assertThatThrownBy(() -> service().parseAccessToken(mfaToken)).isInstanceOf(JwtException.class);
    }

    @Test
    void anAccessTokenIsNeverAnMfaChallenge() {
        String access = service().createAccessToken(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()).token();
        assertThatThrownBy(() -> service().parseMfaToken(access)).isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsExpiredTokens() {
        JwtService expired = new JwtService(SECRET, "iam-test", Duration.ofSeconds(-60), Duration.ofMinutes(5));
        String token = expired.createAccessToken(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()).token();
        assertThatThrownBy(() -> service().parseAccessToken(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsTamperedPayloadAndSignature() {
        String token = service().createAccessToken(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()).token();
        String[] parts = token.split("\\.");
        String badSignature = parts[0] + "." + parts[1] + "." + parts[2].substring(0, parts[2].length() - 3) + "abc";
        String badPayload = parts[0] + "." + parts[1].substring(0, parts[1].length() - 2) + "xx." + parts[2];
        assertThatThrownBy(() -> service().parseAccessToken(badSignature)).isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> service().parseAccessToken(badPayload)).isInstanceOf(RuntimeException.class);
    }

    @Test
    void rejectsTokensSignedWithAnotherKeyOrIssuer() {
        JwtService other = new JwtService("another-secret-that-is-also-longer-than-32-bytes!!", "iam-test",
                Duration.ofMinutes(15), Duration.ofMinutes(5));
        String foreign = other.createAccessToken(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()).token();
        assertThatThrownBy(() -> service().parseAccessToken(foreign)).isInstanceOf(JwtException.class);

        JwtService otherIssuer = new JwtService(SECRET, "someone-else", Duration.ofMinutes(15), Duration.ofMinutes(5));
        String wrongIssuer = otherIssuer.createAccessToken(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()).token();
        assertThatThrownBy(() -> service().parseAccessToken(wrongIssuer)).isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsUnsignedTokensWithAlgNone() {
        String unsigned = "eyJhbGciOiJub25lIn0.eyJzdWIiOiIxMjMifQ.";
        assertThatThrownBy(() -> service().parseAccessToken(unsigned)).isInstanceOf(JwtException.class);
    }

    @Test
    void refusesWeakOrPlaceholderSecrets() {
        assertThatThrownBy(() -> new JwtService("short", "i", Duration.ofMinutes(1), Duration.ofMinutes(1)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtService("", "i", Duration.ofMinutes(1), Duration.ofMinutes(1)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtService("replace-with-a-long-random-value-0123456789abcdef", "i",
                Duration.ofMinutes(1), Duration.ofMinutes(1))).isInstanceOf(IllegalStateException.class);
    }
}
