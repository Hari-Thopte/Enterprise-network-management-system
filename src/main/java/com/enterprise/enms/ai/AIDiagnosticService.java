package com.enterprise.enms.ai;

import com.enterprise.enms.integration.AIServiceClient;
import com.enterprise.enms.models.DeviceCategory;
import com.enterprise.enms.models.NetworkAlert;
import com.enterprise.enms.models.NetworkDevice;
import com.enterprise.enms.models.NetworkGraph;
import com.enterprise.enms.services.ImpactAnalysisService;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;

/**
 * Layer 3 AI Diagnostic Engine: correlates topology dependencies, alerts, and evidence
 * into structured root-cause diagnoses requiring human approval.
 */
public class AIDiagnosticService {

    private final AIServiceClient aiClient;
    private final ImpactAnalysisService impactAnalysisService;

    public AIDiagnosticService(AIServiceClient aiClient) {
        this(aiClient, new ImpactAnalysisService());
    }

    public AIDiagnosticService(AIServiceClient aiClient, ImpactAnalysisService impactAnalysisService) {
        this.aiClient = aiClient;
        this.impactAnalysisService = impactAnalysisService != null ? impactAnalysisService : new ImpactAnalysisService();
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
            recentEvents.add(alert.getSeverity() + ": " + alert.getAlertType() + " on " + alert.getDeviceName());
            if (graph != null) {
                graph.getDeviceByName(alert.getDeviceName()).ifPresent(d -> {
                    if (d.getDepartmentName() != null) {
                        affectedDepts.add(d.getDepartmentName());
                    }
                });
            }
        }

        UpstreamCorrelation upstream = correlateCommonUpstream(graph, affectedDeviceNames);
        String upstreamName = upstream != null ? upstream.deviceName() : "none";
        String upstreamStatus = upstream != null ? upstream.status() : "unknown";

        AIRequest request = new AIRequest(
                openAlerts.isEmpty() ? "routine_health_review" : "network_fault_detected",
                new ArrayList<>(affectedDepts),
                affectedDeviceNames.size(),
                upstreamName,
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

        return buildLocalEvidenceDiagnosis(graph, request, openAlerts, upstream);
    }

    /**
     * Scores candidate infrastructure nodes within 2 topology hops of affected devices,
     * preferring nodes that cover the most affected devices, are unreachable/down, or sit at a higher core tier.
     */
    UpstreamCorrelation correlateCommonUpstream(NetworkGraph graph, Set<String> affectedDeviceNames) {
        if (graph == null || affectedDeviceNames.isEmpty()) {
            return null;
        }
        Map<String, Set<String>> candidateCoverage = new HashMap<>();
        Map<String, Integer> bestHopDistance = new HashMap<>();

        for (String affected : affectedDeviceNames) {
            Map<String, Integer> visitedDepth = new HashMap<>();
            Queue<String> queue = new ArrayDeque<>();
            visitedDepth.put(affected, 0);
            queue.add(affected);

            while (!queue.isEmpty()) {
                String current = queue.poll();
                int depth = visitedDepth.get(current);
                if (depth >= 2) {
                    continue;
                }
                for (String neighbor : graph.getNeighbors(current)) {
                    int nextDepth = depth + 1;
                    if (visitedDepth.containsKey(neighbor)) {
                        continue;
                    }
                    visitedDepth.put(neighbor, nextDepth);
                    queue.add(neighbor);

                    Optional<NetworkDevice> nDev = graph.getDeviceByName(neighbor);
                    if (nDev.isPresent() && isInfrastructure(nDev.get().getCategory())) {
                        candidateCoverage.computeIfAbsent(neighbor, k -> new LinkedHashSet<>()).add(affected);
                        bestHopDistance.merge(neighbor, nextDepth, Math::min);
                    }
                }
            }
        }

        return candidateCoverage.entrySet().stream()
                .map(entry -> {
                    String name = entry.getKey();
                    NetworkDevice dev = graph.getDeviceByName(name).orElse(null);
                    int coverage = entry.getValue().size();
                    int hops = bestHopDistance.getOrDefault(name, 2);
                    boolean down = dev != null && !dev.isPowerOn();
                    int tier = dev != null ? tierWeight(dev.getCategory()) : 0;
                    int score = coverage * 100 + (down ? 30 : 0) + tier * 5 - hops;
                    return new UpstreamCorrelation(
                            name,
                            coverage,
                            hops,
                            down ? "unreachable" : "reachable",
                            score
                    );
                })
                .max(Comparator.comparingInt(UpstreamCorrelation::score))
                .orElse(null);
    }

    private AIResponse buildLocalEvidenceDiagnosis(NetworkGraph graph,
                                                   AIRequest request,
                                                   List<NetworkAlert> openAlerts,
                                                   UpstreamCorrelation upstream) {
        if (openAlerts.isEmpty()) {
            return new AIResponse(
                    List.of(new AIResponse.ProbableCause(
                            "No active network faults observed in current evidence",
                            List.of("0 open alerts recorded", "Topology health checks nominal"),
                            "high (0.95)")),
                    List.of("Continue scheduled monitoring intervals", "Review ML baseline forecasts periodically"),
                    true,
                    "Java Evidence Diagnostic Engine (Local Fallback)"
            );
        }

        List<String> evidence = new ArrayList<>();
        evidence.add(request.affectedDevices() + " device(s) have open alerts (" + openAlerts.size() + " total open alert(s))");
        for (int i = 0; i < Math.min(4, request.recentEvents().size()); i++) {
            evidence.add("Alert evidence: " + request.recentEvents().get(i));
        }
        if (upstream != null) {
            evidence.add("Topology correlation: " + upstream.coveredAffectedDevices() + "/" + request.affectedDevices()
                    + " affected device(s) connect through " + upstream.deviceName()
                    + " (" + upstream.hopDistance() + "-hop, state=" + upstream.status() + ")");
            Set<String> blastRadius = impactAnalysisService.computeImpactedDevices(graph, upstream.deviceName());
            if (!blastRadius.isEmpty()) {
                evidence.add("Estimated blast radius if " + upstream.deviceName() + " fails: "
                        + blastRadius.size() + " downstream device(s) ["
                        + String.join(", ", blastRadius.stream().limit(5).toList())
                        + (blastRadius.size() > 5 ? ", ..." : "") + "]");
            }
        }
        if (!request.affectedDepartments().isEmpty()) {
            evidence.add("Impacted departments: " + String.join(", ", request.affectedDepartments()));
        }

        boolean multiDeviceUpstream = upstream != null && upstream.coveredAffectedDevices() > 1;
        boolean upstreamDown = upstream != null && "unreachable".equals(upstream.status());

        String primaryCause;
        String confidence;
        if (multiDeviceUpstream && upstreamDown) {
            primaryCause = "Upstream infrastructure outage at " + upstream.deviceName()
                    + " impacting " + upstream.coveredAffectedDevices() + " downstream device(s)";
            confidence = "high (0.90)";
        } else if (multiDeviceUpstream) {
            primaryCause = "Shared upstream link or switching degradation at " + upstream.deviceName();
            confidence = "moderate (0.76)";
        } else if (upstreamDown) {
            primaryCause = "Upstream node " + upstream.deviceName() + " unreachable; localized downstream impact on "
                    + openAlerts.get(0).getDeviceName();
            confidence = "moderate (0.78)";
        } else {
            primaryCause = "Localized device or interface fault on " + openAlerts.get(0).getDeviceName();
            confidence = "moderate (0.70)";
        }

        List<String> actions = new ArrayList<>();
        actions.add("Verify physical/logical link and power status on affected device(s)");
        if (upstream != null) {
            actions.add("Inspect uplink interfaces, port counters, and power state on " + upstream.deviceName());
        } else {
            actions.add("Inspect device interface statistics and recent configuration snapshots");
        }
        actions.add("Acknowledge alert or escalate to incident with administrator approval before remediation");

        return new AIResponse(
                List.of(new AIResponse.ProbableCause(primaryCause, evidence, confidence)),
                actions,
                true,
                "Java Evidence Diagnostic Engine (Local Fallback)"
        );
    }

    private static boolean isInfrastructure(DeviceCategory cat) {
        return cat == DeviceCategory.FIREWALL
                || cat == DeviceCategory.ROUTER
                || cat == DeviceCategory.MULTILAYER_SWITCH
                || cat == DeviceCategory.SWITCH
                || cat == DeviceCategory.SERVER;
    }

    private static int tierWeight(DeviceCategory cat) {
        return switch (cat) {
            case FIREWALL -> 4;
            case ROUTER -> 3;
            case MULTILAYER_SWITCH -> 2;
            case SWITCH -> 1;
            default -> 0;
        };
    }

    record UpstreamCorrelation(String deviceName, int coveredAffectedDevices, int hopDistance, String status, int score) {
    }
}
