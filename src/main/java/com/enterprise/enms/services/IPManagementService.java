package com.enterprise.enms.services;

import com.enterprise.enms.models.IPAddressRecord;
import com.enterprise.enms.models.NetworkDevice;
import com.enterprise.enms.models.NetworkGraph;
import com.enterprise.enms.models.NetworkInterface;
import com.enterprise.enms.utils.IPValidator;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Extracts IP records from discovered devices and flags duplicate inventory allocations.
 */
public class IPManagementService {

    public List<IPAddressRecord> collectIpRecords(NetworkGraph graph) {
        if (graph == null) {
            return List.of();
        }
        Map<String, Integer> ipCounts = new HashMap<>();
        for (NetworkDevice device : graph.getDevices()) {
            for (NetworkInterface iface : device.getInterfaces()) {
                String ip = iface.getIpAddress();
                if (IPValidator.isValidIPv4(ip)) {
                    ipCounts.merge(ip, 1, Integer::sum);
                }
            }
        }

        List<IPAddressRecord> records = new ArrayList<>();
        for (NetworkDevice device : graph.getDevices()) {
            for (NetworkInterface iface : device.getInterfaces()) {
                String ip = iface.getIpAddress();
                if (IPValidator.isValidIPv4(ip)) {
                    boolean duplicate = ipCounts.getOrDefault(ip, 0) > 1;
                    records.add(new IPAddressRecord(
                            device.getName(),
                            iface.getName(),
                            ip,
                            iface.getSubnetMask() != null ? iface.getSubnetMask() : "--",
                            iface.isDhcpEnabled() ? "DHCP" : "Static",
                            duplicate
                    ));
                }
            }
        }
        return records;
    }
}
