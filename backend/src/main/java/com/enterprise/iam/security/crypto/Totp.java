package com.enterprise.iam.security.crypto;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;


public final class Totp {

    public static final int STEP_SECONDS = 30;
    public static final int DIGITS = 6;
    private static final int MODULO = 1_000_000;

    private Totp() {
    }

    public static long stepAt(Instant instant) {
        return instant.getEpochSecond() / STEP_SECONDS;
    }

    public static String code(byte[] key, long step) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(key, "HmacSHA1"));
            byte[] hash = mac.doFinal(ByteBuffer.allocate(8).putLong(step).array());
            int offset = hash[hash.length - 1] & 0x0F;
            int binary = ((hash[offset] & 0x7F) << 24)
                    | ((hash[offset + 1] & 0xFF) << 16)
                    | ((hash[offset + 2] & 0xFF) << 8)
                    | (hash[offset + 3] & 0xFF);
            return String.format("%06d", binary % MODULO);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA1 is not available", e);
        }
    }






    public static long verify(byte[] key, String candidate, Instant now, int window) {
        if (candidate == null || candidate.length() != DIGITS) {
            return -1;
        }
        for (int i = 0; i < DIGITS; i++) {
            if (candidate.charAt(i) < '0' || candidate.charAt(i) > '9') {
                return -1;
            }
        }
        long current = stepAt(now);
        byte[] candidateBytes = candidate.getBytes(StandardCharsets.UTF_8);
        long match = -1;
        for (long step = current - window; step <= current + window; step++) {
            byte[] expected = code(key, step).getBytes(StandardCharsets.UTF_8);
            if (MessageDigest.isEqual(expected, candidateBytes)) {
                match = step;
            }
        }
        return match;
    }
}
