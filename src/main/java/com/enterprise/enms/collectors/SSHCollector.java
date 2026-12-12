package com.enterprise.enms.collectors;

import java.util.Map;

/**
 * Verifies SSH transport availability (TCP port 22 reachability).
 * Does not open an authenticated SSH session or execute CLI commands.
 */
public class SSHCollector implements NetworkCollector {

    private final TCPCollector tcpCollector = new TCPCollector();

    @Override
    public String getProtocolName() {
        return "SSH-Transport";
    }

    @Override
    public CollectorResult collect(String targetHost, Map<String, String> options) {
        String port = options != null && options.containsKey("port") ? options.get("port") : "22";
        CollectorResult tcp = tcpCollector.collect(targetHost, Map.of("port", port, "timeoutMs", "2000"));
        return new CollectorResult(
                tcp.reachable(),
                getProtocolName(),
                tcp.reachable()
                        ? "SSH TCP port " + port + " reachable on " + targetHost + " (transport check only)"
                        : "SSH TCP port " + port + " unreachable on " + targetHost,
                tcp.metrics(),
                tcp.attributes()
        );
    }
}
