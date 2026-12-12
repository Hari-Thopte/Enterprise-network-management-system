package com.enterprise.enms.security;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Stores sensitive device credentials (SNMPv3 keys, SSH passwords) encrypted in memory
 * using AES-GCM rather than storing plaintext credentials in MySQL.
 */
public class CredentialVault {

    private static final int GCM_TAG_BITS = 128;
    private static final int IV_BYTES = 12;

    private final SecretKey masterKey;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, EncryptedEntry> store = new ConcurrentHashMap<>();

    public CredentialVault() {
        try {
            KeyGenerator gen = KeyGenerator.getInstance("AES");
            gen.init(256);
            this.masterKey = gen.generateKey();
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to initialize AES CredentialVault", ex);
        }
    }

    public void storeSecret(String keyId, String secret) {
        if (keyId == null || keyId.isBlank() || secret == null) {
            return;
        }
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, masterKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(secret.getBytes(StandardCharsets.UTF_8));
            store.put(keyId, new EncryptedEntry(iv, encrypted));
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to encrypt secret for " + keyId, ex);
        }
    }

    public Optional<String> retrieveSecret(String keyId) {
        EncryptedEntry entry = store.get(keyId);
        if (entry == null) {
            return Optional.empty();
        }
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, masterKey, new GCMParameterSpec(GCM_TAG_BITS, entry.iv()));
            byte[] plain = cipher.doFinal(entry.ciphertext());
            return Optional.of(new String(plain, StandardCharsets.UTF_8));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    public boolean hasSecret(String keyId) {
        return store.containsKey(keyId);
    }

    private record EncryptedEntry(byte[] iv, byte[] ciphertext) {
    }
}
