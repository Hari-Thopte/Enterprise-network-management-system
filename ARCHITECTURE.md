# ENMS 2.0 Architecture

## Component Overview

ENMS 2.0 follows a layered, presenter-driven JavaFX architecture with explicit interfaces around external dependencies (database, collectors, AI service, and optional Packet Tracer IPC).

```mermaid
flowchart LR
    UI["JavaFX Views (login.fxml, dashboard.fxml)"] --> DC["DashboardController (Orchestrator)"]
    DC --> P1["DeviceInventoryPresenter"]
    DC --> P2["TopologyPresenter"]
    DC --> P3["AlertsFaultPresenter"]
    DC --> P4["MonitoringPresenter"]
    DC --> P5["AiDiagnosticsPresenter"]

    P4 --> CM["CollectorManager (Bounded Pool + Semaphores)"]
    CM --> CR["CollectorRegistry"]
    CR --> C1["ICMP / TCP / SNMPv2c / SSH / HTTP / Multicast"]

    P3 --> FM["FaultMonitor (FaultDetectionService)"]
    P5 --> AI["AIDiagnosticService"]
    AI --> DC2["DiagnosticClient (AIServiceClient -> FastAPI)"]
    AI --> IA["ImpactAnalysisService (BFS Blast Radius)"]

    DC --> SG["SimulatorGateway (PacketTracerAdapter | NoOpSimulatorGateway)"]
    DC --> TR["TopologyRepository (DeviceRepository -> MySQL)"]
    DC --> SH["SystemHealthService"]
```

## Core Data Flow: `Collect -> Detect -> Alert -> Diagnose`

1. **Collect**: `MonitoringPresenter` dispatches protocol checks through `CollectorManager`, which enforces global and per-protocol concurrency limits, normalizes timeouts, and records per-protocol metrics in `CollectorMetrics`.
2. **Detect**: `RuleEngine` and `MonitoringService` evaluate collected metrics and device states against deterministic thresholds and consecutive-failure rules.
3. **Alert**: `FaultDetectionService` opens, deduplicates, acknowledges, and resolves `NetworkAlert` records; `AlertsFaultPresenter` updates risk scores and allows incident escalation.
4. **Diagnose**: `AIDiagnosticService` gathers open alerts and affected departments, performs a 2-hop topology correlation (`correlateCommonUpstream`) + blast-radius calculation (`ImpactAnalysisService`), and queries `AIServiceClient` (FastAPI) with automatic retry and local Java fallback.

## Package Structure

- `com.enterprise.enms.controller` — `LoginController`, `DashboardController` (orchestration), and focused presenters (`DeviceInventoryPresenter`, `TopologyPresenter`, `AlertsFaultPresenter`, `MonitoringPresenter`, `AiDiagnosticsPresenter`).
- `com.enterprise.enms.collectors` — `NetworkCollector`, `CollectorRegistry`, `CollectorManager`, `CollectorMetrics`, and protocol implementations.
- `com.enterprise.enms.ai` — `RuleEngine`, `AnomalyDetectionService`, `PredictionService`, `AIDiagnosticService`.
- `com.enterprise.enms.integration` — `DiagnosticClient` / `AIServiceClient`, `SimulatorGateway` / `SimulatorGatewayFactory` / `NoOpSimulatorGateway` / optional `PacketTracerAdapter`.
- `com.enterprise.enms.security` — `CredentialVault`, `PasswordHasher`, `AuthenticationService`, `AuthorizationService`, `AuditService`, `UserSession`, `Role`.
- `com.enterprise.enms.services` — `FaultMonitor` / `FaultDetectionService`, `NetworkMonitor` / `MonitoringService`, `ImpactAnalysisService`, `SecurityService`, `SystemHealthService`, `ReportService`.
- `com.enterprise.enms.database` & `com.enterprise.enms.repository` — `DatabaseConnection`, `DatabaseInitializer`, `TopologyRepository` / `DeviceRepository`.
