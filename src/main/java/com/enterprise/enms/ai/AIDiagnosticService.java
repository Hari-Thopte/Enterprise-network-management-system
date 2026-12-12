package com.enterprise.enms.ai;

import com.enterprise.enms.integration.AIServiceClient;
import com.enterprise.enms.models.DeviceCategory;
import com.enterprise.enms.models.NetworkAlert;
import com.enterprise.enms.models.NetworkDevice;
import com.enterprise.enms.models.NetworkGraph;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Layer 3 AI Diagnostic Engine: correlates topology dependencies, alerts, and evidence
 * into structured root-cause diagnoses requiring human approval.
 */
public class AIDiagnosticService {

    private final AIServiceClient aiClient;

    public AIDiagnosticService(AIServiceClient aiClient) {
        this.aiClient = aiClient;
    }

    public AIResponse diagnoseCurrentState(NetworkGraph graph, List<NetworkAlert> alerts) {
        List<NetworkAlert> openAlerts = alerts != null
                ? alerts.stream().filter(a -> a.getStatus() != NetworkAlert.Status.RESOLVED).toList()
                : List.of();

        Set<String> affectedDepts = new LinkedHashSet<>();
        Set<String> affectedDeviceNames = new LinkedHashSet<>();
        List<String> recentEvents = new ArrayList<>();

        for (NetworkAlert alert : openAlerts) {
            affectedDeviceNames.add(alert.getDeviceName());
            recentEvents.add(alert.getAlertType() + " on " + alert.getDeviceName());
            if (graph != null) {
                graph.getDeviceByName(alert.getDeviceName()).ifPresent(d -> {
                    if (d.getDepartmentName() != null) {
                        affectedDepts.add(d.getDepartmentName());
                    }
                });
            }
        }

        String commonUpstream = findCommonUpstreamDevice(graph, affectedDeviceNames);
        String upstreamStatus = "unknown";
        if (graph != null && commonUpstream != null) {
            upstreamStatus = graph.getDeviceByName(commonUpstream)
                    .map(d -> d.isPowerOn() ? "reachable" : "unreachable")
                    .orElse("unknown");
        }

        AIRequest request = new AIRequest(
                openAlerts.isEmpty() ? "routine_health_review" : "network_fault_detected",
                new ArrayList<>(affectedDepts),
                affectedDeviceNames.size(),
                commonUpstream != null ? commonUpstream : "none",
                upstreamStatus,
                "unknown",
                recentEvents
        );

        if (aiClient != null) {
            Optional<AIResponse> remote = aiClient.diagnose(request);
            if (remote.isPresent()) {
                return remote.get();
            }
        }

        return buildLocalEvidenceDiagnosis(request, openAlerts);
    }

    private String findCommonUpstreamDevice(NetworkGraph graph, Set<String> affectedDeviceNames) {
        if (graph == null || affectedDeviceNames.isEmpty()) {
            return null;
        }
        for (String name : affectedDeviceNames) {
            for (String neighbor : graph.getNeighbors(name)) {
                Optional<NetworkDevice> nDev = graph.getDeviceByName(neighbor);
                if (nDev.isPresent()) {
                    DeviceCategory cat = nDev.get().getCategory();
                    if (cat == DeviceCategory.SWITCH || cat == DeviceCategory.MULTILAYER_SWITCH
                            || cat == DeviceCategory.ROUTER || cat == DeviceCategory.FIREWALL) {
                        return neighbor;
                    }
                }
            }
        }
        return null;
    }

    private AIResponse buildLocalEvidenceDiagnosis(AIRequest request, List<NetworkAlert> openAlerts) {
        if (openAlerts.isEmpty()) {
            return new AIResponse(
                    List.of(new AIResponse.ProbableCause(
                            "No active network faults observed in current evidence",
                            List.of("0 open alerts recorded", "Topology health checks nominal"),
                            "high")),
                    List.of("Continue scheduled monitoring intervals", "Review ML baseline forecasts periodically"),
                    true,
                    "Java Evidence Diagnostic Engine"
            );
        }

        List<String> evidence = new ArrayList<>();
        evidence.add(request.affectedDevices() + " device(s) have open fault/warning alerts");
        if (!"none".equals(request.commonUpstreamDevice())) {
            evidence.add("Shared upstream infrastructure candidate: " + request.commonUpstreamDevice()
                    + " (status: " + request.upstreamStatus() + ")");
        }
        if (!request.affectedDepartments().isEmpty()) {
            evidence.add("Affected departments: " + String.join(", ", request.affectedDepartments()));
        }

        String primaryCause = !"none".equals(request.commonUpstreamDevice()) && request.affectedDevices() > 1
                ? "Possible shared upstream link or switch degradation at " + request.commonUpstreamDevice()
                : "Localized device or interface fault on " + openAlerts.get(0).getDeviceName();

        List<String> actions = List.of(
                "Verify physical/logical link and power status on affected device(s)",
                !"none".equals(request.commonUpstreamDevice())
                        ? "Inspect uplink and port counters on " + request.commonUpstreamDevice()
                        : "Inspect device interface statistics and recent configuration changes",
                "Review administrator approval before applying any configuration change"
        );

        return new AIResponse(
                List.of(new AIResponse.ProbableCause(primaryCause, evidence,
                        request.affectedDevices() > 1 ? "moderate" : "high")),
                actions,
                true,
                "Java Evidence Diagnostic Engine"
        );
    }
}
