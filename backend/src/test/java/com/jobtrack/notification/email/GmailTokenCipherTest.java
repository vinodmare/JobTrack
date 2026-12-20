package com.jobtrack.notification.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;
import org.junit.jupiter.api.Test;

class GmailTokenCipherTest {
    @Test
    void encryptsAndDecryptsWithAesGcm() {
        var cipher = new GmailTokenCipher(Base64.getEncoder().encodeToString(new byte[32]));
        String first = cipher.encrypt("refresh-secret");
        String second = cipher.encrypt("refresh-secret");
        assertThat(first).isNotEqualTo(second);
        assertThat(cipher.decrypt(first)).isEqualTo("refresh-secret");
    }

    @Test
    void rejectsMissingAndIncorrectKeySize() {
        assertThatThrownBy(() -> new GmailTokenCipher("").encrypt("token")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new GmailTokenCipher(Base64.getEncoder().encodeToString(new byte[16])).encrypt("token"))
                .isInstanceOf(IllegalStateException.class);
    }
}
