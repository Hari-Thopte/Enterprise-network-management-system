package com.enterprise.enms.models;

import java.time.Instant;

/**
 * Represents a normalized raw network metric collected from a device or interface.
 */
public record NetworkMetric(
        String deviceName,
        String interfaceName,
        String metricName,
        double value,
        String unit,
        String collectionMethod,
        Instant collectedAtUtc
) {
    public NetworkMetric(String deviceName, String interfaceName, String metricName,
                         double value, String unit, String collectionMethod) {
        this(deviceName, interfaceName, metricName, value, unit, collectionMethod, Instant.now());
    }
}
