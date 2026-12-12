package com.enterprise.enms.services;

import com.enterprise.enms.models.NetworkDevice;
import com.enterprise.enms.models.NetworkGraph;
import com.enterprise.enms.models.NetworkInterface;
import com.enterprise.enms.models.VLANRecord;

import java.util.ArrayList;
import java.util.List;

/**
 * Collects read-only VLAN membership information from discovered switch ports.
 */
public class VLANService {

    public List<VLANRecord> collectVlanRecords(NetworkGraph graph) {
        if (graph == null) {
            return List.of();
        }
        List<VLANRecord> records = new ArrayList<>();
        for (NetworkDevice device : graph.getDevices()) {
            for (NetworkInterface iface : device.getInterfaces()) {
                Integer vlanId = iface.getAccessVlan();
                if (vlanId != null && vlanId > 0) {
                    records.add(new VLANRecord(
                            vlanId,
                            "VLAN " + vlanId,
                            device.getName(),
                            iface.getName(),
                            "Access"
                    ));
                }
            }
        }
        return records;
    }
}
