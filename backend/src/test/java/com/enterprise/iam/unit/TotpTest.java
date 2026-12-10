package com.enterprise.iam.unit;

import static org.assertj.core.api.Assertions.assertThat;

import com.enterprise.iam.security.crypto.Base32;
import com.enterprise.iam.security.crypto.Totp;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class TotpTest {

    private static final byte[] RFC_KEY = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);

    @Test
    void matchesRfc6238TestVectors() {
        long[] times = {59L, 1111111109L, 1111111111L, 1234567890L, 2000000000L, 20000000000L};
        String[] codes = {"287082", "081804", "050471", "005924", "279037", "353130"};
        for (int i = 0; i < times.length; i++) {
            assertThat(Totp.code(RFC_KEY, times[i] / 30)).isEqualTo(codes[i]);
        }
    }

    @Test
    void acceptsCodesWithinTheWindowAndReturnsTheStep() {
        Instant now = Instant.ofEpochSecond(1234567890L);
        long step = Totp.stepAt(now);
        assertThat(Totp.verify(RFC_KEY, Totp.code(RFC_KEY, step), now, 1)).isEqualTo(step);
        assertThat(Totp.verify(RFC_KEY, Totp.code(RFC_KEY, step - 1), now, 1)).isEqualTo(step - 1);
        assertThat(Totp.verify(RFC_KEY, Totp.code(RFC_KEY, step + 1), now, 1)).isEqualTo(step + 1);
    }

    @Test
    void rejectsCodesOutsideTheWindow() {
        Instant now = Instant.ofEpochSecond(1234567890L);
        long step = Totp.stepAt(now);
        assertThat(Totp.verify(RFC_KEY, Totp.code(RFC_KEY, step - 3), now, 1)).isEqualTo(-1);
        assertThat(Totp.verify(RFC_KEY, Totp.code(RFC_KEY, step + 3), now, 1)).isEqualTo(-1);
    }

    @Test
    void rejectsMalformedInput() {
        Instant now = Instant.now();
        assertThat(Totp.verify(RFC_KEY, null, now, 1)).isEqualTo(-1);
        assertThat(Totp.verify(RFC_KEY, "12345", now, 1)).isEqualTo(-1);
        assertThat(Totp.verify(RFC_KEY, "abcdef", now, 1)).isEqualTo(-1);
        assertThat(Totp.verify(RFC_KEY, "1234567", now, 1)).isEqualTo(-1);
    }

    @Test
    void base32RoundTripsAndKnowsTheRfcVector() {
        assertThat(Base32.encode(RFC_KEY)).isEqualTo("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ");
        assertThat(Base32.decode("gezd gnbv gy3t qojq gezd gnbv gy3t qojq")).isEqualTo(RFC_KEY);
        byte[] random = new byte[20];
        new java.security.SecureRandom().nextBytes(random);
        assertThat(Base32.decode(Base32.encode(random))).isEqualTo(random);
    }
}
