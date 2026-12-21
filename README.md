# Enterprise Network Management System (ENMS 2.0)

> An enterprise-minded Network Management System in JavaFX featuring pluggable multi-protocol collectors, AES-256-GCM credential protection, RBAC/audit logging, and a hybrid Java + FastAPI root-cause diagnostic engine.

`Java 21 LTS` · `JavaFX 23` · `Maven` · `SNMP4J` · `MySQL` · `Python FastAPI` · `scikit-learn` · `SLF4J + Logback` · `Docker` · `JUnit 5`

---

## Overview

ENMS 2.0 is a desktop-first Network Management System designed with production-minded engineering practices:

- **Pluggable Collector Framework**: Supports ICMP, TCP, SNMPv2c, SSH transport, HTTP/RESTCONF, and Multicast discovery via `CollectorRegistry` and `CollectorManager` with bounded thread pools, global/per-protocol concurrency limits, enforced timeouts, and per-protocol latency/success metrics.
- **Hybrid 3-Layer AI Diagnostic Engine**:
  1. **Layer 1 (Java Rules)**: Deterministic threshold evaluation (`RuleEngine`).
  2. **Layer 2 (ML Anomaly & Forecast)**: Optional Python FastAPI service (`IsolationForest` / trend forecasting) with automatic local Java statistical fallback.
  3. **Layer 3 (Root-Cause & Blast Radius)**: 2-hop topology correlation (`AIDiagnosticService` + `ImpactAnalysisService`) producing numbered evidence chains, confidence scores, and human-in-the-loop recommendations.
- **Security Hardening**: PBKDF2WithHmacSHA256 authentication, session-enforced RBAC (`Administrator`, `Network Engineer`, `Viewer`), AES-256-GCM `CredentialVault` with persistent/env-based key management, and UTC audit logging to MySQL `audit_logs`.
- **Optional Cisco Packet Tracer IPC**: Decoupled behind `SimulatorGateway` and the `packet-tracer` Maven profile so the application builds, tests, and runs cleanly in standalone environments without the Packet Tracer JAR.

---

## Architecture Overview

See [ARCHITECTURE.md](ARCHITECTURE.md) for the full component diagram and data flow (`collect -> detect -> alert -> diagnose`), and [SECURITY.md](SECURITY.md) for credential, authentication, and RBAC details.

```
[LoginController] -> [DashboardController (Orchestrator)]
                        ├── DeviceInventoryPresenter
                        ├── TopologyPresenter
                        ├── AlertsFaultPresenter
                        ├── MonitoringPresenter -> CollectorManager -> CollectorRegistry
                        ├── AiDiagnosticsPresenter -> AIDiagnosticService -> AIServiceClient (FastAPI / Fallback)
                        └── SystemHealthService (DB + AI + PT + Collector Metrics)
```

---

## Quick Start

### 1. Local Development (Maven)

**Prerequisites**: Java 21 LTS, Maven 3.9+, (optional) MySQL 8.x, (optional) Python 3.12+ for FastAPI AI.

```bash
# Run unit tests (builds cleanly without Cisco Packet Tracer JAR)
mvn test

# Run the JavaFX desktop application
mvn javafx:run
```

> **Local Demo Accounts** (used automatically when MySQL is offline, or seeded into MySQL on schema init):
> - `admin` / `Admin@123!` (`Administrator`)
> - `engineer` / `Engineer@123!` (`Network Engineer`)
> - `viewer` / `Viewer@123!` (`Viewer`)
>
> Override defaults via `ENMS_ADMIN_PASSWORD`, `ENMS_ENGINEER_PASSWORD`, `ENMS_VIEWER_PASSWORD`.

### 2. Optional Python AI Service

```bash
cd ai-service
pip install -r requirements.txt
uvicorn app:app --host 127.0.0.1 --port 8000
```

### 3. Optional Cisco Packet Tracer Profile

If Cisco Packet Tracer 9.0.0 is installed at the default Windows path, the `packet-tracer` Maven profile auto-activates. You can also explicitly enable or disable it:

```bash
# Force standalone build without PT JAR
mvn test -P!packet-tracer

# Enable PT JAR explicitly
mvn test -Ppacket-tracer
```

### 4. Docker Compose (App + MySQL + AI Service)

```bash
docker compose up --build
```

---

## Environment Variables

| Variable | Description | Default |
|---|---|---|
| `ENMS_DB_URL` | JDBC URL for MySQL | `jdbc:mysql://localhost:3306/enterprise_network_db?...` |
| `ENMS_DB_USER` | Database username | `root` |
| `ENMS_DB_PASSWORD` | Database password | `""` |
| `ENMS_AI_URL` | Python FastAPI AI base URL | `http://127.0.0.1:8000` |
| `ENMS_PT_ENABLED` | Enable/disable Packet Tracer IPC (`true`/`false`) | `true` (if JAR present) |
| `ENMS_VAULT_MASTER_KEY` | Base64-encoded 256-bit AES key for `CredentialVault` | *(optional)* |
| `ENMS_VAULT_PASSPHRASE` | Passphrase for PBKDF2 key derivation if master key unset | *(optional)* |

---

## Screenshots

### 1. Authenticated Login Screen (PBKDF2 + RBAC)
![ENMS Login Screen](docs/screenshots/01-login.png)

### 2. Main Dashboard (KPIs, System Health & Activity Log)
![ENMS Main Dashboard](docs/screenshots/02-dashboard.png)

### 3. Live Network Topology Canvas
![ENMS Live Network Topology](docs/screenshots/03-topology.png)

### 4. Security, Alerts & SHA-256 Config Snapshots
![ENMS Security and Incidents](docs/screenshots/04-security.png)

### 5. Hybrid AI Root-Cause Diagnosis & Evidence Chain
![ENMS AI Root-Cause Diagnosis](docs/screenshots/05-ai-diagnosis.png)

---

## Design Decisions & Trade-Offs

- **JavaFX Desktop vs. Microservices**: Kept as a modular single-process desktop application with clean service interfaces (`FaultMonitor`, `NetworkMonitor`, `DiagnosticClient`, `SimulatorGateway`) rather than over-engineering into Spring Boot microservices.
- **Hybrid AI with Explicit Fallback**: The Python FastAPI service enhances anomaly detection and forecasting, while every diagnostic path degrades gracefully to deterministic Java rules + 2-hop topology correlation when the AI service is offline.
- **Optional Packet Tracer IPC**: Decoupled via `SimulatorGateway` so CI/CD, Docker, and real-network deployments work without proprietary Cisco JARs.
