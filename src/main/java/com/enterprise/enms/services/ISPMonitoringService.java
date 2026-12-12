package com.enterprise.enms.services;

import com.enterprise.enms.collectors.ICMPCollector;
import com.enterprise.enms.collectors.NetworkCollector;
import com.enterprise.enms.models.NetworkMetric;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Monitors multiple ISP/WAN paths and compares latency and packet loss (Module 8).
 */
public class ISPMonitoringService {

    private final ICMPCollector icmpCollector = new ICMPCollector();

    public List<IspHealth> checkIspPaths(List<IspTarget> targets) {
        List<IspHealth> results = new ArrayList<>();
        for (IspTarget target : targets) {
            NetworkCollector.CollectorResult res = icmpCollector.collect(target.gatewayIp(), Map.of("timeoutMs", "1500"));
            double latency = res.metrics().stream()
                    .filter(m -> "latency_ms".equals(m.metricName()))
                    .mapToDouble(NetworkMetric::value)
                    .findFirst().orElse(0.0);
            double loss = res.metrics().stream()
                    .filter(m -> "packet_loss_percent".equals(m.metricName()))
                    .mapToDouble(NetworkMetric::value)
                    .findFirst().orElse(res.reachable() ? 0.0 : 100.0);
            results.add(new IspHealth(
                    target.name(),
                    target.gatewayIp(),
                    target.role(),
                    res.reachable() ? "UP" : "DOWN",
                    latency,
                    loss
            ));
        }
        return results;
    }

    public record IspTarget(String name, String gatewayIp, String role) {
    }

    public record IspHealth(String name, String gatewayIp, String role, String status,
                            double latencyMs, double packetLossPct) {
    }
}
