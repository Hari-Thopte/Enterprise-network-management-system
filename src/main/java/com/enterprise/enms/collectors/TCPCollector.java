package com.enterprise.enms.collectors;

import com.enterprise.enms.models.NetworkMetric;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;
import java.util.Map;

/**
 * Verifies TCP service availability and response latency for enterprise servers and network services.
 */
public class TCPCollector implements NetworkCollector {

    @Override
    public String getProtocolName() {
        return "TCP";
    }

    @Override
    public CollectorResult collect(String targetHost, Map<String, String> options) {
        int port = parsePort(options != null ? options.get("port") : null, 80);
        int timeoutMs = parsePort(options != null ? options.get("timeoutMs") : null, 2000);
        long startNs = System.nanoTime();
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(targetHost, port), timeoutMs);
            double latencyMs = (System.nanoTime() - startNs) / 1_000_000.0;
            return new CollectorResult(
                    true,
                    "TCP",
                    String.format("TCP %s:%d open (%.1f ms)", targetHost, port, latencyMs),
                    List.of(new NetworkMetric(targetHost, "tcp/" + port, "latency_ms", latencyMs, "ms", "TCP")),
                    Map.of("port", String.valueOf(port))
            );
        } catch (IOException ex) {
            return new CollectorResult(
                    false,
                    "TCP",
                    "TCP " + targetHost + ":" + port + " closed/unreachable: " + ex.getMessage(),
                    List.of(),
                    Map.of("port", String.valueOf(port))
            );
        }
    }

    private static int parsePort(String val, int fallback) {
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
