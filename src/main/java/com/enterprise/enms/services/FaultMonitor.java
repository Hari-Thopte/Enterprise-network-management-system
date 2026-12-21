package com.enterprise.enms.services;

import com.enterprise.enms.models.IPAddressRecord;
import com.enterprise.enms.models.NetworkAlert;
import com.enterprise.enms.models.NetworkDevice;
import com.enterprise.enms.models.NetworkGraph;

import java.util.List;

/**
 * Abstraction for threshold-based fault detection and alert lifecycle management.
 */
public interface FaultMonitor {

    void recordDeviceFailure(NetworkDevice device, int consecutiveFailures);

    void inspectTopologyFaults(NetworkGraph graph, List<IPAddressRecord> ipRecords);

    boolean acknowledgeAlert(NetworkAlert alert);

    void resolveDeviceAlerts(String deviceName);

    List<NetworkAlert> getAlerts();

    long getOpenAlertCount();
}
