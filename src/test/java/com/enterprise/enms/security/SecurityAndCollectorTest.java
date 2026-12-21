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

import javax.crypto.SecretKey;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SecurityAndCollectorTest {

    @Test
    void credentialVaultPersistsKeyAndSecretsAcrossRestarts(@TempDir Path tempDir) {
        Path keyPath = tempDir.resolve("vault.key");
        Path storePath = tempDir.resolve("vault.store");

        CredentialVault vault1 = new CredentialVault(keyPath, storePath);
        vault1.storeSecret("router0-ssh", "SuperSecret123!");
        assertTrue(vault1.hasSecret("router0-ssh"));

        // Simulate application restart loading the same key and encrypted store
        CredentialVault vault2 = new CredentialVault(keyPath, storePath);
        assertEquals("SuperSecret123!", vault2.retrieveSecret("router0-ssh").orElse(""));
        assertTrue(vault2.removeSecret("router0-ssh"));
        assertFalse(vault2.hasSecret("router0-ssh"));
    }

    @Test
    void credentialVaultResolvesKeyFromEnvironmentVariables() {
        byte[] rawKey = new byte[32];
        for (int i = 0; i < rawKey.length; i++) {
            rawKey[i] = (byte) (i + 1);
        }
        String b64 = Base64.getEncoder().encodeToString(rawKey);
        SecretKey envKey = CredentialVault.resolveMasterKey(null, Map.of(CredentialVault.ENV_MASTER_KEY, b64));
        assertArrayEquals(rawKey, envKey.getEncoded());

        SecretKey passKey1 = CredentialVault.resolveMasterKey(null, Map.of(
                CredentialVault.ENV_PASSPHRASE, "StrongPassphrase!23",
                CredentialVault.ENV_SALT, "unit-test-salt"));
        SecretKey passKey2 = CredentialVault.resolveMasterKey(null, Map.of(
                CredentialVault.ENV_PASSPHRASE, "StrongPassphrase!23",
                CredentialVault.ENV_SALT, "unit-test-salt"));
        assertArrayEquals(passKey1.getEncoded(), passKey2.getEncoded());
    }

    @Test
    void passwordHasherAndAuthenticationServiceWorkWithoutPlaintextLeakage() {
        char[] pwd = "MySecurePassword!9".toCharArray();
        String hash = PasswordHasher.hash(pwd);
        assertTrue(PasswordHasher.verify("MySecurePassword!9".toCharArray(), hash));
        assertFalse(PasswordHasher.verify("WrongPassword".toCharArray(), hash));
        assertFalse(PasswordHasher.verify("x".toCharArray(), "malformed"));

        AuditService audit = new AuditService();
        AuthenticationService auth = new AuthenticationService(null, audit);

        Optional<UserSession> adminSession = auth.authenticate("admin", "Admin@123!".toCharArray());
        assertTrue(adminSession.isPresent());
        assertEquals(Role.ADMINISTRATOR, adminSession.get().role());

        Optional<UserSession> badLogin = auth.authenticate("admin", "WrongPass!".toCharArray());
        assertTrue(badLogin.isEmpty());

        Optional<UserSession> invalidUser = auth.authenticate("bad user!!", "Admin@123!".toCharArray());
        assertTrue(invalidUser.isEmpty());

        auth.logout(adminSession.get());
        assertEquals(4, audit.getEntries().size());
        assertTrue(audit.getEntries().stream().noneMatch(e -> e.details().contains("Admin@123!") || e.details().contains("WrongPass!")));
    }

    @Test
    void rbacEnforcesRolePermissions() {
        AuthorizationService auth = new AuthorizationService();
        assertTrue(auth.canModifyDatabaseOrUsers(Role.ADMINISTRATOR));
        assertFalse(auth.canModifyDatabaseOrUsers(Role.NETWORK_ENGINEER));
        assertFalse(auth.canModifyDatabaseOrUsers(Role.VIEWER));

        assertTrue(auth.canRunCollectorsAndMonitoring(Role.ADMINISTRATOR));
        assertTrue(auth.canRunCollectorsAndMonitoring(Role.NETWORK_ENGINEER));
        assertFalse(auth.canRunCollectorsAndMonitoring(Role.VIEWER));

        assertTrue(auth.canAcknowledgeAlerts(Role.NETWORK_ENGINEER));
        assertFalse(auth.canAcknowledgeAlerts(Role.VIEWER));

        assertTrue(auth.canAccessCredentials(Role.NETWORK_ENGINEER));
        assertFalse(auth.canAccessCredentials(Role.VIEWER));

        assertTrue(auth.canExportReports(Role.VIEWER));
        assertFalse(auth.canExportReports(null));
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
