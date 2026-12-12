package com.enterprise.enms.services;

import com.enterprise.enms.models.DeviceCategory;
import com.enterprise.enms.models.IPAddressRecord;
import com.enterprise.enms.models.NetworkAlert;
import com.enterprise.enms.models.NetworkDevice;
import com.enterprise.enms.models.NetworkGraph;
import com.enterprise.enms.models.NetworkInterface;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MonitoringAndFaultTest {

    @Test
    void generatesAlertOnlyAfterThresholdAndResolvesOnRecovery() {
        NetworkGraph graph = new NetworkGraph();
        NetworkDevice core = new NetworkDevice("u1", "Router0", "2911", "ROUTER", DeviceCategory.ROUTER);
        core.setPowerOn(false);
        graph.addDevice(core);

        FaultDetectionService faultService = new FaultDetectionService(2);
        MonitoringService monitoringService = new MonitoringService();

        // First failure: below threshold -> 0 alerts
        MonitoringService.MonitoringSnapshot snap1 = monitoringService.evaluateGraph(graph, faultService);
        assertEquals(0, snap1.availableDevices());
        assertEquals(0.0, snap1.availabilityPercent(), 0.01);
        assertEquals(0, faultService.getOpenAlertCount());

        // Second consecutive failure: meets threshold -> CRITICAL alert
        monitoringService.evaluateGraph(graph, faultService);
        assertEquals(1, faultService.getOpenAlertCount());
        assertEquals(NetworkAlert.Severity.CRITICAL, faultService.getAlerts().get(0).getSeverity());

        // Device recovers -> alert resolved
        core.setPowerOn(true);
        monitoringService.evaluateGraph(graph, faultService);
        assertEquals(0, faultService.getOpenAlertCount());
        assertEquals(NetworkAlert.Status.RESOLVED, faultService.getAlerts().get(0).getStatus());
    }

    @Test
    void detectsDuplicateIpAndSecuritySnapshotChangeAndExportsCsv(@TempDir Path tempDir) throws Exception {
        NetworkGraph graph = new NetworkGraph();
        NetworkDevice asa = new NetworkDevice("u1", "ASA0", "5505", "ASA", DeviceCategory.FIREWALL);
        asa.setPowerOn(true);
        NetworkInterface if1 = new NetworkInterface("p1", "Vlan1", "ETHERNET");
        if1.setIpAddress("192.168.1.1");
        if1.setSubnetMask("255.255.255.0");
        if1.setPortUp(true);
        asa.addInterface(if1);

        NetworkDevice pc = new NetworkDevice("u2", "PC0", "PC-PT", "PC", DeviceCategory.DESKTOP);
        pc.setPowerOn(true);
        NetworkInterface if2 = new NetworkInterface("p2", "FastEthernet0", "ETHERNET");
        if2.setIpAddress("192.168.1.1");
        if2.setSubnetMask("255.255.255.0");
        if2.setPortUp(true);
        pc.addInterface(if2);

        graph.addDevice(asa);
        graph.addDevice(pc);

        IPManagementService ipService = new IPManagementService();
        List<IPAddressRecord> ips = ipService.collectIpRecords(graph);
        assertEquals(2, ips.size());
        assertTrue(ips.stream().allMatch(IPAddressRecord::duplicateInInventory));

        SecurityService securityService = new SecurityService();
        var baseline = securityService.evaluateSecurityInventory(graph);
        assertEquals(1, baseline.size());
        assertEquals("Baseline", baseline.get(0).changeStatus());

        if1.setIpAddress("192.168.1.254");
        var changed = securityService.evaluateSecurityInventory(graph);
        assertEquals("Changed", changed.get(0).changeStatus());

        ReportService reportService = new ReportService();
        Path csv = tempDir.resolve("inventory.csv");
        reportService.exportDeviceInventoryCsv(csv, graph);
        String content = Files.readString(csv);
        assertTrue(content.contains("ASA0"));
        assertTrue(content.contains("PC0"));
    }
}
