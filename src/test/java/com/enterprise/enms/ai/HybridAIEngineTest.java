package com.enterprise.enms.ai;

import com.enterprise.enms.models.DeviceCategory;
import com.enterprise.enms.models.NetworkAlert;
import com.enterprise.enms.models.NetworkConnection;
import com.enterprise.enms.models.NetworkDevice;
import com.enterprise.enms.models.NetworkGraph;
import com.enterprise.enms.models.NetworkMetric;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HybridAIEngineTest {

    @Test
    void ruleEngineTriggersDeterministicAlerts() {
        RuleEngine engine = new RuleEngine();
        List<NetworkAlert> alerts = engine.evaluateMetrics(List.of(
                new NetworkMetric("Router0", "Gi0/0", "bandwidth_utilization_pct", 92.0, "%", "SNMP"),
                new NetworkMetric("Switch1", null, "cpu_utilization", 90.0, "%", "SNMP"),
                new NetworkMetric("PC1", null, "packet_loss_percent", 100.0, "%", "ICMP")
        ));
        assertEquals(3, alerts.size());
        assertEquals("High bandwidth", alerts.get(0).getAlertType());
        assertEquals("High CPU", alerts.get(1).getAlertType());
        assertEquals("Device unreachable", alerts.get(2).getAlertType());
    }

    @Test
    void anomalyAndForecastProduceBoundedResults() {
        AnomalyDetectionService anomaly = new AnomalyDetectionService(null);
        var anomRes = anomaly.analyzeSeries("Switch1", "bandwidth_utilization_pct",
                List.of(20.0, 22.0, 21.0, 23.0, 21.5, 95.0));
        assertTrue(anomRes.anomalyDetected());

        PredictionService prediction = new PredictionService(null);
        var forecast = prediction.forecast("Router0", "cpu_utilization",
                List.of(25.0, 30.0, 35.0, 40.0), 2);
        assertTrue(forecast.predictedValue() > 40.0);
        assertTrue(forecast.confidenceLow() <= forecast.predictedValue());
        assertTrue(forecast.confidenceHigh() >= forecast.predictedValue());
    }

    @Test
    void aiDiagnosticCorrelatesSharedUpstreamAndRequiresApproval() {
        NetworkGraph graph = new NetworkGraph();
        NetworkDevice mls = new NetworkDevice("u1", "Multilayer Switch1", "3560-24PS", "MULTI_LAYER_SWITCH", DeviceCategory.MULTILAYER_SWITCH);
        NetworkDevice pc1 = new NetworkDevice("u2", "Finance-PC1", "PC-PT", "PC", DeviceCategory.DESKTOP);
        NetworkDevice pc2 = new NetworkDevice("u3", "HR-PC1", "PC-PT", "PC", DeviceCategory.DESKTOP);
        graph.addDevice(mls);
        graph.addDevice(pc1);
        graph.addDevice(pc2);
        graph.addConnection(new NetworkConnection("c1", "Multilayer Switch1", "Fa0/1", "Finance-PC1", "Fa0", "ETHERNET", true));
        graph.addConnection(new NetworkConnection("c2", "Multilayer Switch1", "Fa0/2", "HR-PC1", "Fa0", "ETHERNET", true));

        List<NetworkAlert> alerts = List.of(
                new NetworkAlert("Finance-PC1", "Device unreachable", NetworkAlert.Severity.HIGH, "Timeout"),
                new NetworkAlert("HR-PC1", "Device unreachable", NetworkAlert.Severity.HIGH, "Timeout")
        );

        AIDiagnosticService diag = new AIDiagnosticService(null);
        AIResponse resp = diag.diagnoseCurrentState(graph, alerts);
        assertTrue(resp.requiresHumanApproval());
        assertFalse(resp.probableCauses().isEmpty());
        assertTrue(resp.probableCauses().get(0).cause().contains("Multilayer Switch1"));
        assertTrue(resp.probableCauses().get(0).evidence().stream().anyMatch(e -> e.contains("Topology correlation")));
    }

    @Test
    void aiDiagnosticScoresUnreachableCoreUpstreamAcrossTwoHops() {
        NetworkGraph graph = new NetworkGraph();
        NetworkDevice coreRouter = new NetworkDevice("r0", "CoreRouter", "2911", "ROUTER", DeviceCategory.ROUTER);
        coreRouter.setPowerOn(false);
        NetworkDevice sw1 = new NetworkDevice("s1", "Switch1", "2960", "SWITCH", DeviceCategory.SWITCH);
        NetworkDevice pc1 = new NetworkDevice("p1", "PC1", "PC-PT", "PC", DeviceCategory.DESKTOP);
        NetworkDevice pc2 = new NetworkDevice("p2", "PC2", "PC-PT", "PC", DeviceCategory.DESKTOP);

        graph.addDevice(coreRouter);
        graph.addDevice(sw1);
        graph.addDevice(pc1);
        graph.addDevice(pc2);
        graph.addConnection(new NetworkConnection("c1", "CoreRouter", "Gi0/0", "Switch1", "Gi0/1", "ETHERNET", false));
        graph.addConnection(new NetworkConnection("c2", "Switch1", "Fa0/1", "PC1", "Fa0", "ETHERNET", true));
        graph.addConnection(new NetworkConnection("c3", "Switch1", "Fa0/2", "PC2", "Fa0", "ETHERNET", true));

        List<NetworkAlert> alerts = List.of(
                new NetworkAlert("PC1", "Device unreachable", NetworkAlert.Severity.HIGH, "Timeout"),
                new NetworkAlert("PC2", "Device unreachable", NetworkAlert.Severity.HIGH, "Timeout")
        );

        AIDiagnosticService diag = new AIDiagnosticService(null);
        AIResponse resp = diag.diagnoseCurrentState(graph, alerts);
        AIResponse.ProbableCause cause = resp.probableCauses().get(0);
        assertTrue(cause.cause().contains("CoreRouter"));
        assertTrue(cause.confidence().startsWith("high"));
        assertTrue(cause.evidence().stream().anyMatch(e -> e.contains("blast radius")));
    }
}
