package com.enterprise.enms.services;

import com.enterprise.enms.models.NetworkDevice;
import com.enterprise.enms.models.NetworkGraph;

import java.util.HashMap;
import java.util.Map;

/**
 * Tracks device availability checks and calculates availability percentages.
 */
public class MonitoringService implements NetworkMonitor {

    private final Map<String, Integer> consecutiveFailures = new HashMap<>();
    private final Map<String, Boolean> lastStatus = new HashMap<>();
    private int totalValidChecks = 0;
    private int successfulChecks = 0;

    public synchronized MonitoringSnapshot evaluateGraph(NetworkGraph graph, FaultDetectionService faultService) {
        if (graph == null || graph.getDeviceCount() == 0) {
            return new MonitoringSnapshot(0, 0, 0, 0.0);
        }

        int available = 0;
        int unavailable = 0;

        for (NetworkDevice device : graph.getDevices()) {
            boolean up = device.isPowerOn();
            totalValidChecks++;
            if (up) {
                successfulChecks++;
                available++;
                consecutiveFailures.put(device.getName(), 0);
                Boolean prev = lastStatus.put(device.getName(), true);
                if (Boolean.FALSE.equals(prev) && faultService != null) {
                    faultService.resolveDeviceAlerts(device.getName());
                }
            } else {
                unavailable++;
                int failures = consecutiveFailures.merge(device.getName(), 1, Integer::sum);
                lastStatus.put(device.getName(), false);
                if (faultService != null) {
                    faultService.recordDeviceFailure(device, failures);
                }
            }
        }

        double availabilityPct = totalValidChecks > 0
                ? (successfulChecks * 100.0) / totalValidChecks
                : 0.0;
        return new MonitoringSnapshot(graph.getDeviceCount(), available, unavailable, availabilityPct);
    }

    public synchronized double getCumulativeAvailabilityPercent() {
        return totalValidChecks > 0 ? (successfulChecks * 100.0) / totalValidChecks : 0.0;
    }

    public record MonitoringSnapshot(int totalDevices, int availableDevices, int unavailableDevices,
                                     double availabilityPercent) {
    }
}
