package com.enterprise.enms;

import com.enterprise.enms.ai.AIDiagnosticService;
import com.enterprise.enms.ai.AIResponse;
import com.enterprise.enms.ai.RuleEngine;
import com.enterprise.enms.collectors.CollectorManager;
import com.enterprise.enms.collectors.CollectorRegistry;
import com.enterprise.enms.collectors.NetworkCollector;
import com.enterprise.enms.database.DatabaseConnection;
import com.enterprise.enms.integration.AIServiceClient;
import com.enterprise.enms.integration.NoOpSimulatorGateway;
import com.enterprise.enms.models.DeviceCategory;
import com.enterprise.enms.models.NetworkAlert;
import com.enterprise.enms.models.NetworkConnection;
import com.enterprise.enms.models.NetworkDevice;
import com.enterprise.enms.models.NetworkGraph;
import com.enterprise.enms.models.NetworkMetric;
import com.enterprise.enms.services.FaultDetectionService;
import com.enterprise.enms.services.SystemHealthService;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class EndToEndPipelineTest {

    @Test
    void collectDetectAlertDiagnoseEndToEndWithAiFallback() {
        // 1. Collect (mocked unreachable/high-latency collector via pluggable registry)
        CollectorRegistry registry = new CollectorRegistry();
        registry.register("SNMP", new NetworkCollector() {
            @Override
            public String getProtocolName() {
                return "SNMP";
            }

            @Override
            public CollectorResult collect(String targetHost, Map<String, String> options) {
                return new CollectorResult(true, "SNMP", "High utilization",
                        List.of(new NetworkMetric(targetHost, "Gi0/1", "bandwidth_utilization_pct", 94.0, "%", "SNMP")),
                        Map.of());
            }
        });

        try (CollectorManager manager = new CollectorManager(registry)) {
            NetworkCollector.CollectorResult collected = manager.execute("SNMP", "Switch1", Map.of());
            assertTrue(collected.reachable());

            // 2. Detect
            RuleEngine ruleEngine = new RuleEngine();
            List<NetworkAlert> alerts = ruleEngine.evaluateMetrics(collected.metrics());
            assertEquals(1, alerts.size());

            // 3. Alert lifecycle
            FaultDetectionService faultService = new FaultDetectionService();
            assertTrue(faultService.acknowledgeAlert(alerts.get(0)));
            assertEquals(NetworkAlert.Status.ACKNOWLEDGED, alerts.get(0).getStatus());

            // 4. Diagnose (with unreachable Python AI service -> graceful local fallback)
            AIServiceClient offlineAi = new AIServiceClient("http://127.0.0.1:19999", Duration.ofMillis(200), Duration.ofMillis(300));
            assertFalse(offlineAi.isHealthy());

            NetworkGraph graph = new NetworkGraph();
            NetworkDevice router = new NetworkDevice("r1", "CoreRouter", "2911", "ROUTER", DeviceCategory.ROUTER);
            NetworkDevice sw = new NetworkDevice("s1", "Switch1", "2960", "SWITCH", DeviceCategory.SWITCH);
            graph.addDevice(router);
            graph.addDevice(sw);
            graph.addConnection(new NetworkConnection("c1", "CoreRouter", "Gi0/0", "Switch1", "Gi0/1", "ETHERNET", true));

            AIDiagnosticService diag = new AIDiagnosticService(offlineAi);
            AIResponse response = diag.diagnoseCurrentState(graph, alerts);
            assertTrue(response.engineSource().contains("Fallback"));
            assertFalse(response.probableCauses().isEmpty());
            assertTrue(response.requiresHumanApproval());
        }
    }

    @Test
    void systemHealthReportsUnreachableDatabaseAndAiGracefully() {
        DatabaseConnection badDb = new DatabaseConnection("jdbc:mysql://127.0.0.1:19998/nonexistent?connectTimeout=200", "root", "");
        assertFalse(badDb.testConnection());

        AIServiceClient offlineAi = new AIServiceClient("http://127.0.0.1:19999", Duration.ofMillis(200), Duration.ofMillis(300));
        try (CollectorManager manager = new CollectorManager(CollectorRegistry.createDefault())) {
            SystemHealthService healthService = new SystemHealthService(
                    badDb, offlineAi, new NoOpSimulatorGateway("disabled"), manager.getMetrics());
            SystemHealthService.SystemHealthSnapshot snap = healthService.checkHealth();
            assertFalse(snap.databaseReachable());
            assertFalse(snap.pythonAiReachable());
            assertFalse(snap.packetTracerAvailable());
            assertTrue(snap.formatSummary().contains("DB: OFFLINE"));
        }
    }
}
