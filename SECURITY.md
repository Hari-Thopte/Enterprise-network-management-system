# ENMS 2.0 Security Model

## 1. Credential Protection (`CredentialVault`)

- **Algorithm**: AES-256-GCM (`AES/GCM/NoPadding`) with a 128-bit authentication tag and a fresh 12-byte `SecureRandom` IV per secret.
- **Master Key Management** (never regenerated randomly on restart):
  1. Explicit `SecretKey` constructor (tests / custom keystores).
  2. `ENMS_VAULT_MASTER_KEY` environment variable (Base64-encoded 256-bit key).
  3. `ENMS_VAULT_PASSPHRASE` (+ optional `ENMS_VAULT_SALT`) derived via `PBKDF2WithHmacSHA256` (120,000 iterations).
  4. Persistent local key file (`config/vault.key`), generated once on first run with restricted owner-only permissions (POSIX) and gitignored.
- **Persistence**: Encrypted entries (`base64(keyId):base64(iv):base64(ciphertext)`) are stored in `config/vault.store` (gitignored); plaintext credentials are never written to disk or MySQL.

## 2. Authentication & Password Storage

- **Password Hashing**: `PasswordHasher` uses `PBKDF2WithHmacSHA256` with a 16-byte random salt, 120,000 iterations, and constant-time comparison (`MessageDigest.isEqual`).
- **Directory**: `AuthenticationService` authenticates against MySQL `users` and `roles` tables using `PreparedStatement`, with a PBKDF2-verified local fallback directory for offline evaluation.
- **Session**: Authenticated users receive an immutable `UserSession(username, role, authenticatedAtUtc)`. Self-service role switching is disabled; users must sign out to change accounts.

## 3. Role-Based Access Control (RBAC)

`AuthorizationService` enforces permissions across all sensitive operations:

| Capability | Administrator | Network Engineer | Viewer |
|---|:---:|:---:|:---:|
| View Dashboard, Topology & Reports | Yes | Yes | Yes |
| Export CSV / PDF Reports | Yes | Yes | Yes |
| Run Collectors, PTMP & Monitoring | Yes | Yes | No |
| Access Vault Credentials | Yes | Yes | No |
| Acknowledge Alerts & Create Incidents | Yes | Yes | No |
| Sync MySQL Schema / Modify DB | Yes | No | No |

Denied actions are logged as `PERMISSION_DENIED` events in `AuditService`.

## 4. Audit Logging & Secret Hygiene

- `AuditService` records UTC-timestamped events (`LOGIN_SUCCESS`, `LOGIN_FAILED`, `LOGOUT`, `CREDENTIAL_STORE`, `CREDENTIAL_ACCESS`, `ALERT_ACKNOWLEDGE`, `CREATE_INCIDENT`, `SYNC_MYSQL`, `RUN_COLLECTOR`, `EXPORT_CSV`, `EXPORT_PDF`, `PERMISSION_DENIED`) in memory and persists to MySQL `audit_logs` when reachable.
- Passwords, SNMP community strings, and PTMP ExApp secrets are **never** written to logs, `CollectorResult.summary()`, or audit details.
- All JDBC queries use `PreparedStatement` with parameterized inputs, and UI host/port/IP inputs are validated before execution.
