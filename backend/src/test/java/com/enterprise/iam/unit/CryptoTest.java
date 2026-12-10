package com.enterprise.iam.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.enterprise.iam.security.crypto.AesGcmCipher;
import com.enterprise.iam.security.crypto.TokenHasher;
import java.security.SecureRandom;
import org.junit.jupiter.api.Test;

class CryptoTest {

    private static byte[] key() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return key;
    }

    @Test
    void encryptsAndDecrypts() {
        AesGcmCipher cipher = new AesGcmCipher(key());
        String encrypted = cipher.encrypt("JBSWY3DPEHPK3PXP");
        assertThat(encrypted).doesNotContain("JBSWY3DPEHPK3PXP");
        assertThat(cipher.decrypt(encrypted)).isEqualTo("JBSWY3DPEHPK3PXP");
    }

    @Test
    void sameInputGivesDifferentCiphertext() {
        AesGcmCipher cipher = new AesGcmCipher(key());
        assertThat(cipher.encrypt("secret")).isNotEqualTo(cipher.encrypt("secret"));
    }

    @Test
    void detectsTamperingAndWrongKeys() {
        AesGcmCipher cipher = new AesGcmCipher(key());
        String encrypted = cipher.encrypt("secret");
        String tampered = encrypted.substring(0, encrypted.length() - 2) + (encrypted.endsWith("AA") ? "BB" : "AA");
        assertThatThrownBy(() -> cipher.decrypt(tampered)).isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> new AesGcmCipher(key()).decrypt(encrypted)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectsKeysOfTheWrongLength() {
        assertThatThrownBy(() -> new AesGcmCipher(new byte[16])).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void hashesTokensWithSha256AndGeneratesUniqueTokens() {
        assertThat(TokenHasher.sha256("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        assertThat(TokenHasher.newToken()).hasSize(43).isNotEqualTo(TokenHasher.newToken());
    }
}
