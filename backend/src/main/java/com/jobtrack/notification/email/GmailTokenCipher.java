package com.jobtrack.notification.email;

import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Encrypts OAuth bearer tokens at rest with AES-256-GCM. The key is never persisted by the app. */
@Component
public class GmailTokenCipher {
    private static final int IV_BYTES = 12;
    private final String encodedKey;
    private final SecureRandom random = new SecureRandom();

    public GmailTokenCipher(@Value("${app.email.gmail.token-encryption-key:}") String encodedKey) {
        this.encodedKey = encodedKey;
    }

    public void validateKey() { key(); }

    public String encrypt(String clearText) {
        try {
            byte[] iv = new byte[IV_BYTES]; random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key(), new GCMParameterSpec(128, iv));
            byte[] encrypted = cipher.doFinal(clearText.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array());
        } catch (Exception ex) { throw new IllegalStateException("Gmail token encryption is unavailable", ex); }
    }

    public String decrypt(String value) {
        try {
            byte[] data = Base64.getDecoder().decode(value);
            if (data.length <= IV_BYTES) throw new IllegalArgumentException("Invalid encrypted token");
            byte[] iv = java.util.Arrays.copyOfRange(data, 0, IV_BYTES);
            byte[] encrypted = java.util.Arrays.copyOfRange(data, IV_BYTES, data.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(encrypted), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception ex) { throw new IllegalStateException("Stored Gmail credentials could not be decrypted", ex); }
    }

    private SecretKeySpec key() {
        if (encodedKey == null || encodedKey.isBlank()) throw new IllegalStateException("Set GMAIL_TOKEN_ENCRYPTION_KEY before connecting Gmail");
        byte[] key = Base64.getDecoder().decode(encodedKey);
        if (key.length != 32) throw new IllegalStateException("GMAIL_TOKEN_ENCRYPTION_KEY must decode to exactly 32 bytes");
        return new SecretKeySpec(key, "AES");
    }
}
