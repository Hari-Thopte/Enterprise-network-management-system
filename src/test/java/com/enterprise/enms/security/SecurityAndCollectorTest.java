package com.enterprise.enms.security;

import com.enterprise.enms.models.DeviceCategory;
import com.enterprise.enms.models.NetworkAlert;
import com.enterprise.enms.models.NetworkConnection;
import com.enterprise.enms.models.NetworkDevice;
import com.enterprise.enms.models.NetworkGraph;
import com.enterprise.enms.services.BandwidthService;
import com.enterprise.enms.services.ImpactAnalysisService;
import com.enterprise.enms.services.ReportService;
import com.enterprise.enms.services.SecurityService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SecurityAndCollectorTest {

    @Test
    void credentialVaultEncryptsAndDecryptsSecrets() {
        CredentialVault vault = new CredentialVault();
        vault.storeSecret("router0-ssh", "SuperSecret123!");
        assertTrue(vault.hasSecret("router0-ssh"));
        assertEquals("SuperSecret123!", vault.retrieveSecret("router0-ssh").orElse(""));
    }

    @Test
    void rbacEnforcesRolePermissions() {
        AuthorizationService auth = new AuthorizationService();
        assertTrue(auth.canModifyDatabaseOrUsers(Role.ADMINISTRATOR));
        assertFalse(auth.canModifyDatabaseOrUsers(Role.NETWORK_ENGINEER));
        assertTrue(auth.canRunCollectorsAndMonitoring(Role.NETWORK_ENGINEER));
        assertFalse(auth.canRunCollectorsAndMonitoring(Role.VIEWER));
        assertTrue(auth.canExportReports(Role.VIEWER));
    }

    @Test
    void bandwidthServiceHandles32BitWraparound() {
        BandwidthService bw = new BandwidthService();
        long prev = (1L << 32) - 1000L;
        long curr = 1500L;
        double bps = bw.calculateBandwidthBps(prev, curr, 10.0);
        assertEquals(2000.0, bps, 0.01);
        assertEquals(20.0, bw.calculateUtilizationPercent(20_000_000.0, 100_000_000L), 0.01);
    }

    @Test
    void impactAnalysisAndRiskScoreAndPdfExport(@TempDir Path tempDir) throws Exception {
        NetworkGraph graph = new NetworkGraph();
        graph.addDevice(new NetworkDevice("u1", "Router0", "2911", "ROUTER", DeviceCategory.ROUTER));
        graph.addDevice(new NetworkDevice("u2", "Switch0", "2960", "SWITCH", DeviceCategory.SWITCH));
        graph.addConnection(new NetworkConnection("c1", "Router0", "Gi0/0", "Switch0", "Fa0/1", "ETHERNET", true));

        ImpactAnalysisService impact = new ImpactAnalysisService();
        assertEquals(Set.of("Switch0"), impact.computeImpactedDevices(graph, "Router0"));

        SecurityService sec = new SecurityService();
        int score = sec.calculateRiskScore(graph,
                List.of(new NetworkAlert("Router0", "Device unreachable", NetworkAlert.Severity.CRITICAL, "Down")),
                List.of());
        assertTrue(score >= 20);

        Path pdf = tempDir.resolve("report.pdf");
        new ReportService().exportSummaryPdf(pdf, "ENMS 2.0 Test Report\nLine 2");
        assertTrue(Files.exists(pdf) && Files.size(pdf) > 0);
    }
}
