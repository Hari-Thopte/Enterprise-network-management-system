package com.enterprise.enms.collectors;

import java.util.Map;

/**
 * Verifies NETCONF/RESTCONF transport availability (TCP port 830 reachability by default).
 * Does not execute NETCONF RPCs or retrieve YANG datastores.
 */
public class NetconfCollector implements NetworkCollector {

    private final TCPCollector tcpCollector = new TCPCollector();

    @Override
    public String getProtocolName() {
        return "NETCONF-Transport";
    }

    @Override
    public CollectorResult collect(String targetHost, Map<String, String> options) {
        String port = options != null && options.containsKey("port") ? options.get("port") : "830";
        CollectorResult res = tcpCollector.collect(targetHost, Map.of("port", port, "timeoutMs", "2000"));
        return new CollectorResult(
                res.reachable(),
                getProtocolName(),
                res.reachable()
                        ? "NETCONF TCP port " + port + " reachable on " + targetHost + " (transport check only)"
                        : "NETCONF TCP port " + port + " unreachable on " + targetHost,
                res.metrics(),
                res.attributes()
        );
    }
}
