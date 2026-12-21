package com.enterprise.enms.services;

import com.enterprise.enms.collectors.CollectorMetrics;
import com.enterprise.enms.database.DatabaseConnection;
import com.enterprise.enms.integration.DiagnosticClient;
import com.enterprise.enms.integration.SimulatorGateway;

import java.util.Map;
import java.util.Objects;

/**
 * Aggregates live system health across database, AI service, simulator integration, and collectors.
 */
public class SystemHealthService {

    private final DatabaseConnection dbConnection;
    private final DiagnosticClient aiClient;
    private final SimulatorGateway simulatorGateway;
    private final CollectorMetrics collectorMetrics;

    public SystemHealthService(DatabaseConnection dbConnection,
                               DiagnosticClient aiClient,
                               SimulatorGateway simulatorGateway,
                               CollectorMetrics collectorMetrics) {
        this.dbConnection = Objects.requireNonNull(dbConnection);
        this.aiClient = Objects.requireNonNull(aiClient);
        this.simulatorGateway = Objects.requireNonNull(simulatorGateway);
        this.collectorMetrics = Objects.requireNonNull(collectorMetrics);
    }

    public SystemHealthSnapshot checkHealth() {
        boolean dbUp = dbConnection.testConnection();
        boolean aiUp = aiClient.isHealthy();
        boolean ptAvailable = simulatorGateway.isAvailable();

        long ok = 0;
        long fail = 0;
        for (Map.Entry<String, CollectorMetrics.Snapshot> e : collectorMetrics.getAllSnapshots().entrySet()) {
            ok += e.getValue().successCount();
            fail += e.getValue().failureCount();
        }
        return new SystemHealthSnapshot(dbUp, aiUp, ptAvailable, ok, fail);
    }

    public record SystemHealthSnapshot(
            boolean databaseReachable,
            boolean pythonAiReachable,
            boolean packetTracerAvailable,
            long collectorSuccesses,
            long collectorFailures
    ) {
        public String formatSummary() {
            return String.format("DB: %s | AI: %s | PT: %s | Collectors: %d ok / %d fail",
                    databaseReachable ? "UP" : "OFFLINE",
                    pythonAiReachable ? "FastAPI UP" : "Java Fallback",
                    packetTracerAvailable ? "Enabled" : "Standalone",
                    collectorSuccesses,
                    collectorFailures);
        }
    }
}
