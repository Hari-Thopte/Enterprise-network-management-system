package com.enterprise.enms.security;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Stores sensitive device credentials (SNMP community strings, SNMPv3 keys, SSH passwords, PTMP secrets)
 * encrypted using AES-256-GCM.
 *
 * <p>Master key resolution order:
 * <ol>
 *     <li>Explicit {@link SecretKey} supplied via constructor (for tests or custom keystores).</li>
 *     <li>{@code ENMS_VAULT_MASTER_KEY} environment variable (Base64-encoded 256-bit AES key).</li>
 *     <li>{@code ENMS_VAULT_PASSPHRASE} environment variable (derived via PBKDF2WithHmacSHA256, 120,000 iterations).</li>
 *     <li>Persistent local key file (defaults to {@code config/vault.key}), generated once on first run and
 *         reused across restarts so encrypted entries remain decryptable.</li>
 * </ol>
 */
public class CredentialVault {

    public static final String ENV_MASTER_KEY = "ENMS_VAULT_MASTER_KEY";
    public static final String ENV_PASSPHRASE = "ENMS_VAULT_PASSPHRASE";
    public static final String ENV_SALT = "ENMS_VAULT_SALT";

    private static final int AES_KEY_BITS = 256;
    private static final int GCM_TAG_BITS = 128;
    private static final int IV_BYTES = 12;
    private static final int PBKDF2_ITERATIONS = 120_000;
    private static final Path DEFAULT_KEY_PATH = Path.of("config", "vault.key");

    private final SecretKey masterKey;
    private final Path storePath;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, EncryptedEntry> store = new ConcurrentHashMap<>();

    public CredentialVault() {
        this(resolveMasterKey(DEFAULT_KEY_PATH, System.getenv()), null);
    }

    public CredentialVault(Path keyPath, Path storePath) {
        this(resolveMasterKey(keyPath, System.getenv()), storePath);
    }

    public CredentialVault(SecretKey masterKey, Path storePath) {
        this.masterKey = Objects.requireNonNull(masterKey, "masterKey must not be null");
        this.storePath = storePath;
        if (storePath != null && Files.exists(storePath)) {
            loadStore(storePath);
        }
    }

    /**
     * Resolves the AES-256 master key from environment variables or a persistent local key file.
     */
    static SecretKey resolveMasterKey(Path keyPath, Map<String, String> env) {
        String base64Key = env != null ? env.get(ENV_MASTER_KEY) : null;
        if (base64Key != null && !base64Key.isBlank()) {
            byte[] decoded = Base64.getDecoder().decode(base64Key.trim());
            if (decoded.length != 32) {
                throw new IllegalStateException(ENV_MASTER_KEY + " must decode to exactly 32 bytes (256 bits)");
            }
            return new SecretKeySpec(decoded, "AES");
        }

        String passphrase = env != null ? env.get(ENV_PASSPHRASE) : null;
        if (passphrase != null && !passphrase.isBlank()) {
            String saltValue = env.getOrDefault(ENV_SALT, "enms-vault-default-salt-v2");
            return deriveKeyFromPassphrase(passphrase.toCharArray(), saltValue.getBytes(StandardCharsets.UTF_8));
        }

        return loadOrCreateKeyFile(keyPath != null ? keyPath : DEFAULT_KEY_PATH);
    }

    public static SecretKey deriveKeyFromPassphrase(char[] passphrase, byte[] salt) {
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            PBEKeySpec spec = new PBEKeySpec(passphrase, salt, PBKDF2_ITERATIONS, AES_KEY_BITS);
            byte[] keyBytes = factory.generateSecret(spec).getEncoded();
            spec.clearPassword();
            return new SecretKeySpec(keyBytes, "AES");
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to derive AES key from passphrase", ex);
        }
    }

    private static SecretKey loadOrCreateKeyFile(Path keyPath) {
        try {
            if (Files.exists(keyPath)) {
                String encoded = Files.readString(keyPath, StandardCharsets.UTF_8).trim();
                byte[] decoded = Base64.getDecoder().decode(encoded);
                if (decoded.length != 32) {
                    throw new IllegalStateException("Invalid master key length in " + keyPath);
                }
                return new SecretKeySpec(decoded, "AES");
            }
            if (keyPath.getParent() != null) {
                Files.createDirectories(keyPath.getParent());
            }
            KeyGenerator gen = KeyGenerator.getInstance("AES");
            gen.init(AES_KEY_BITS);
            SecretKey generated = gen.generateKey();
            Files.writeString(keyPath, Base64.getEncoder().encodeToString(generated.getEncoded()), StandardCharsets.UTF_8);
            restrictFilePermissions(keyPath);
            return generated;
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to initialize persistent CredentialVault key at " + keyPath, ex);
        }
    }

    private static void restrictFilePermissions(Path path) {
        try {
            Files.setPosixFilePermissions(path, Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE));
        } catch (UnsupportedOperationException | IOException ignored) {
            // Windows / non-POSIX filesystems: best-effort only.
        }
    }

    public void storeSecret(String keyId, String secret) {
        if (keyId == null || keyId.isBlank() || secret == null) {
            return;
        }
        String sanitizedId = keyId.trim();
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, masterKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(secret.getBytes(StandardCharsets.UTF_8));
            store.put(sanitizedId, new EncryptedEntry(iv, encrypted));
            persistStoreIfConfigured();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to encrypt secret for " + sanitizedId, ex);
        }
    }

    public Optional<String> retrieveSecret(String keyId) {
        if (keyId == null || keyId.isBlank()) {
            return Optional.empty();
        }
        EncryptedEntry entry = store.get(keyId.trim());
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
        return keyId != null && store.containsKey(keyId.trim());
    }

    public boolean removeSecret(String keyId) {
        if (keyId == null || keyId.isBlank()) {
            return false;
        }
        boolean removed = store.remove(keyId.trim()) != null;
        if (removed) {
            persistStoreIfConfigured();
        }
        return removed;
    }

    public Set<String> listKeyIds() {
        return Collections.unmodifiableSet(store.keySet());
    }

    private void persistStoreIfConfigured() {
        if (storePath == null) {
            return;
        }
        try {
            if (storePath.getParent() != null) {
                Files.createDirectories(storePath.getParent());
            }
            StringBuilder sb = new StringBuilder();
            Base64.Encoder encoder = Base64.getEncoder();
            for (Map.Entry<String, EncryptedEntry> e : store.entrySet()) {
                String encodedKeyId = encoder.encodeToString(e.getKey().getBytes(StandardCharsets.UTF_8));
                String encodedIv = encoder.encodeToString(e.getValue().iv());
                String encodedCipher = encoder.encodeToString(e.getValue().ciphertext());
                sb.append(encodedKeyId).append(':').append(encodedIv).append(':').append(encodedCipher).append('\n');
            }
            Files.writeString(storePath, sb.toString(), StandardCharsets.UTF_8);
            restrictFilePermissions(storePath);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to persist encrypted credential store", ex);
        }
    }

    private void loadStore(Path path) {
        try {
            Base64.Decoder decoder = Base64.getDecoder();
            for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                String[] parts = trimmed.split(":");
                if (parts.length != 3) {
                    continue;
                }
                String keyId = new String(decoder.decode(parts[0]), StandardCharsets.UTF_8);
                byte[] iv = decoder.decode(parts[1]);
                byte[] ciphertext = decoder.decode(parts[2]);
                store.put(keyId, new EncryptedEntry(iv, ciphertext));
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to load encrypted credential store from " + path, ex);
        }
    }

    @Override
    public String toString() {
        return "CredentialVault{entries=" + store.size() + "}";
    }

    private record EncryptedEntry(byte[] iv, byte[] ciphertext) {
    }
}
