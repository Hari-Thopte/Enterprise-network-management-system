package com.enterprise.enms.services;

import com.enterprise.enms.models.DeviceCategory;
import com.enterprise.enms.models.IPAddressRecord;
import com.enterprise.enms.models.NetworkAlert;
import com.enterprise.enms.models.NetworkConnection;
import com.enterprise.enms.models.NetworkDevice;
import com.enterprise.enms.models.NetworkGraph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Threshold-based fault detection and alert lifecycle service.
 */
public class FaultDetectionService implements FaultMonitor {

    private final int failureThreshold;
    private final List<NetworkAlert> alerts = new ArrayList<>();

    public FaultDetectionService() {
        this(2);
    }

    public FaultDetectionService(int failureThreshold) {
        if (failureThreshold < 1) {
            throw new IllegalArgumentException("failureThreshold must be >= 1");
        }
        this.failureThreshold = failureThreshold;
    }

    public int getFailureThreshold() {
        return failureThreshold;
    }

    public synchronized void recordDeviceFailure(NetworkDevice device, int consecutiveFailures) {
        if (consecutiveFailures < failureThreshold) {
            return;
        }
        boolean alreadyOpen = alerts.stream().anyMatch(a ->
                a.getStatus() == NetworkAlert.Status.OPEN
                        && a.getDeviceName().equals(device.getName())
                        && "Device unavailable".equals(a.getAlertType()));
        if (alreadyOpen) {
            return;
        }

        NetworkAlert.Severity severity = isCoreInfrastructure(device.getCategory())
                ? NetworkAlert.Severity.CRITICAL
                : NetworkAlert.Severity.HIGH;
        alerts.add(new NetworkAlert(
                device.getName(),
                "Device unavailable",
                severity,
                device.getName() + " (" + device.getCategory().getDisplayName() + ") failed "
                        + consecutiveFailures + " consecutive reachability checks."
        ));
    }

    public synchronized void inspectTopologyFaults(NetworkGraph graph, List<IPAddressRecord> ipRecords) {
        if (graph != null) {
            for (NetworkConnection link : graph.getConnections()) {
                if (!link.up()) {
                    String key = link.sourceDeviceName() + " <-> " + link.destinationDeviceName();
                    boolean exists = alerts.stream().anyMatch(a ->
                            a.getStatus() == NetworkAlert.Status.OPEN
                                    && a.getDeviceName().equals(link.sourceDeviceName())
                                    && "Link failure".equals(a.getAlertType()));
                    if (!exists) {
                        alerts.add(new NetworkAlert(
                                link.sourceDeviceName(),
                                "Link failure",
                                NetworkAlert.Severity.MEDIUM,
                                "Link down between " + key + " (" + link.sourceInterfaceName()
                                        + " -> " + link.destinationInterfaceName() + ")"
                        ));
                    }
                }
            }
        }
        if (ipRecords != null) {
            for (IPAddressRecord rec : ipRecords) {
                if (rec.duplicateInInventory()) {
                    boolean exists = alerts.stream().anyMatch(a ->
                            a.getStatus() == NetworkAlert.Status.OPEN
                                    && a.getDeviceName().equals(rec.deviceName())
                                    && "Duplicate IP allocation".equals(a.getAlertType()));
                    if (!exists) {
                        alerts.add(new NetworkAlert(
                                rec.deviceName(),
                                "Duplicate IP allocation",
                                NetworkAlert.Severity.MEDIUM,
                                "Duplicate IP " + rec.ipAddress() + " found on " + rec.deviceName()
                                        + " (" + rec.interfaceName() + "); requires verification."
                        ));
                    }
                }
            }
        }
    }

    public synchronized boolean acknowledgeAlert(NetworkAlert alert) {
        if (alert == null || alert.getStatus() != NetworkAlert.Status.OPEN) {
            return false;
        }
        alert.acknowledge();
        return true;
    }

    public synchronized void resolveDeviceAlerts(String deviceName) {
        for (NetworkAlert alert : alerts) {
            if (alert.getDeviceName().equals(deviceName) && alert.getStatus() != NetworkAlert.Status.RESOLVED) {
                alert.resolve();
            }
        }
    }

    public synchronized List<NetworkAlert> getAlerts() {
        return Collections.unmodifiableList(new ArrayList<>(alerts));
    }

    public synchronized long getOpenAlertCount() {
        return alerts.stream().filter(a -> a.getStatus() == NetworkAlert.Status.OPEN).count();
    }

    private static boolean isCoreInfrastructure(DeviceCategory category) {
        return category == DeviceCategory.ROUTER
                || category == DeviceCategory.FIREWALL
                || category == DeviceCategory.MULTILAYER_SWITCH
                || category == DeviceCategory.SERVER;
    }
}
