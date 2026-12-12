package com.enterprise.enms.ai;

import com.enterprise.enms.models.NetworkAlert;
import com.enterprise.enms.models.NetworkMetric;

import java.util.ArrayList;
import java.util.List;

/**
 * Layer 1 deterministic rule engine for predictable, explainable network conditions.
 */
public class RuleEngine {

    private double bandwidthThresholdPct = 85.0;
    private double cpuThresholdPct = 85.0;
    private double latencyThresholdMs = 150.0;
    private double packetLossThresholdPct = 5.0;

    public void setBandwidthThresholdPct(double bandwidthThresholdPct) {
        this.bandwidthThresholdPct = bandwidthThresholdPct;
    }

    public void setCpuThresholdPct(double cpuThresholdPct) {
        this.cpuThresholdPct = cpuThresholdPct;
    }

    public void setLatencyThresholdMs(double latencyThresholdMs) {
        this.latencyThresholdMs = latencyThresholdMs;
    }

    public void setPacketLossThresholdPct(double packetLossThresholdPct) {
        this.packetLossThresholdPct = packetLossThresholdPct;
    }

    public List<NetworkAlert> evaluateMetrics(List<NetworkMetric> metrics) {
        if (metrics == null || metrics.isEmpty()) {
            return List.of();
        }
        List<NetworkAlert> triggered = new ArrayList<>();
        for (NetworkMetric m : metrics) {
            switch (m.metricName()) {
                case "bandwidth_utilization_pct" -> {
                    if (m.value() > bandwidthThresholdPct) {
                        triggered.add(new NetworkAlert(m.deviceName(), "High bandwidth",
                                NetworkAlert.Severity.HIGH,
                                String.format("Interface %s utilization %.1f%% exceeds %.1f%% threshold",
                                        m.interfaceName(), m.value(), bandwidthThresholdPct)));
                    }
                }
                case "cpu_utilization" -> {
                    if (m.value() > cpuThresholdPct) {
                        triggered.add(new NetworkAlert(m.deviceName(), "High CPU",
                                NetworkAlert.Severity.HIGH,
                                String.format("CPU utilization %.1f%% exceeds %.1f%% threshold",
                                        m.value(), cpuThresholdPct)));
                    }
                }
                case "latency_ms" -> {
                    if (m.value() > latencyThresholdMs) {
                        triggered.add(new NetworkAlert(m.deviceName(), "High latency",
                                NetworkAlert.Severity.MEDIUM,
                                String.format("Latency %.1f ms exceeds %.1f ms threshold",
                                        m.value(), latencyThresholdMs)));
                    }
                }
                case "packet_loss_percent" -> {
                    if (m.value() >= 100.0) {
                        triggered.add(new NetworkAlert(m.deviceName(), "Device unreachable",
                                NetworkAlert.Severity.CRITICAL,
                                "100% packet loss observed via " + m.collectionMethod()));
                    } else if (m.value() > packetLossThresholdPct) {
                        triggered.add(new NetworkAlert(m.deviceName(), "Packet loss",
                                NetworkAlert.Severity.HIGH,
                                String.format("Packet loss %.1f%% exceeds %.1f%% threshold",
                                        m.value(), packetLossThresholdPct)));
                    }
                }
                case "interface_errors" -> {
                    if (m.value() > 10.0) {
                        triggered.add(new NetworkAlert(m.deviceName(), "Interface errors",
                                NetworkAlert.Severity.MEDIUM,
                                String.format("Abnormal interface errors (%.0f) on %s",
                                        m.value(), m.interfaceName())));
                    }
                }
                default -> {
                    // Other metrics are evaluated by ML anomaly detection.
                }
            }
        }
        return triggered;
    }
}
