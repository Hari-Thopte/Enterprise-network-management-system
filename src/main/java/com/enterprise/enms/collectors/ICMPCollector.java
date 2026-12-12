package com.enterprise.enms.collectors;

import com.enterprise.enms.models.NetworkMetric;

import java.io.IOException;
import java.net.InetAddress;
import java.util.List;
import java.util.Map;

/**
 * Collects real device reachability and round-trip latency via ICMP / InetAddress.
 */
public class ICMPCollector implements NetworkCollector {

    private static final int DEFAULT_TIMEOUT_MS = 2000;

    @Override
    public String getProtocolName() {
        return "ICMP";
    }

    @Override
    public CollectorResult collect(String targetHost, Map<String, String> options) {
        int timeoutMs = parseInt(options != null ? options.get("timeoutMs") : null, DEFAULT_TIMEOUT_MS);
        long startNs = System.nanoTime();
        try {
            InetAddress address = InetAddress.getByName(targetHost);
            boolean reachable = address.isReachable(timeoutMs);
            double latencyMs = (System.nanoTime() - startNs) / 1_000_000.0;
            List<NetworkMetric> metrics = List.of(
                    new NetworkMetric(targetHost, null, "latency_ms", latencyMs, "ms", "ICMP"),
                    new NetworkMetric(targetHost, null, "packet_loss_percent", reachable ? 0.0 : 100.0, "%", "ICMP")
            );
            String summary = reachable
                    ? String.format("ICMP reachable in %.1f ms", latencyMs)
                    : "ICMP unreachable (timeout " + timeoutMs + " ms)";
            return new CollectorResult(reachable, "ICMP", summary, metrics,
                    Map.of("hostAddress", address.getHostAddress()));
        } catch (IOException ex) {
            return new CollectorResult(false, "ICMP", "ICMP check failed: " + ex.getMessage(),
                    List.of(new NetworkMetric(targetHost, null, "packet_loss_percent", 100.0, "%", "ICMP")),
                    Map.of());
        }
    }

    private static int parseInt(String val, int fallback) {
        if (val == null || val.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(val.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }
}
