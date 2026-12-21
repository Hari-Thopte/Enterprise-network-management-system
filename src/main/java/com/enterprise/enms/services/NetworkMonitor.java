package com.enterprise.enms.services;

import com.enterprise.enms.models.NetworkGraph;

/**
 * Abstraction for device availability monitoring and SLA calculation.
 */
public interface NetworkMonitor {

    MonitoringService.MonitoringSnapshot evaluateGraph(NetworkGraph graph, FaultDetectionService faultService);

    double getCumulativeAvailabilityPercent();
}
