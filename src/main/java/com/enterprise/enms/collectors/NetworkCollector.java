package com.enterprise.enms.collectors;

import com.enterprise.enms.models.NetworkMetric;

import java.util.List;
import java.util.Map;

/**
 * Common contract for real-network protocol collectors (SNMP, ICMP, TCP, SSH, Syslog, NETCONF, Telemetry).
 */
public interface NetworkCollector {

    String getProtocolName();

    default int defaultTimeoutMs() {
        return 2500;
    }

    CollectorResult collect(String targetHost, Map<String, String> options);

    record CollectorResult(
            boolean reachable,
            String protocol,
            String summary,
            List<NetworkMetric> metrics,
            Map<String, String> attributes
    ) {
    }
}
