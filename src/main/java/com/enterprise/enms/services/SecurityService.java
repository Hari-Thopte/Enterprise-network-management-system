package com.enterprise.enms.services;

import com.enterprise.enms.models.DeviceCategory;
import com.enterprise.enms.models.NetworkAlert;
import com.enterprise.enms.models.NetworkDevice;
import com.enterprise.enms.models.NetworkGraph;
import com.enterprise.enms.models.NetworkInterface;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Provides security inventory, unknown device detection, risk scoring, and SHA-256 snapshot comparison.
 */
public class SecurityService {

    private final Map<String, String> lastSnapshotHashes = new HashMap<>();

    public int calculateRiskScore(NetworkGraph graph, List<NetworkAlert> alerts, List<SecuritySnapshot> snapshots) {
        int score = 0;
        if (alerts != null) {
            long criticalOpen = alerts.stream()
                    .filter(a -> a.getStatus() != NetworkAlert.Status.RESOLVED
                            && a.getSeverity() == NetworkAlert.Severity.CRITICAL)
                    .count();
            long otherOpen = alerts.stream()
                    .filter(a -> a.getStatus() != NetworkAlert.Status.RESOLVED
                            && a.getSeverity() != NetworkAlert.Severity.CRITICAL)
                    .count();
            score += (int) Math.min(50, criticalOpen * 20 + otherOpen * 5);
        }
        if (snapshots != null) {
            long changed = snapshots.stream().filter(s -> "Changed".equals(s.changeStatus())).count();
            score += (int) Math.min(30, changed * 15);
        }
        if (graph != null) {
            long firewalls = graph.getDevices().stream()
                    .filter(d -> d.getCategory() == DeviceCategory.FIREWALL && d.isPowerOn())
                    .count();
            if (firewalls == 0 && graph.getDeviceCount() > 0) {
                score += 20;
            }
        }
        return Math.min(100, score);
    }

    public List<String> detectUnknownDevices(NetworkGraph graph, Set<String> approvedDeviceNames) {
        if (graph == null || approvedDeviceNames == null || approvedDeviceNames.isEmpty()) {
            return List.of();
        }
        List<String> unknown = new ArrayList<>();
        for (NetworkDevice d : graph.getDevices()) {
            if (!approvedDeviceNames.contains(d.getName())) {
                unknown.add(d.getName());
            }
        }
        return unknown;
    }

    public List<SecuritySnapshot> evaluateSecurityInventory(NetworkGraph graph) {
        if (graph == null) {
            return List.of();
        }
        List<SecuritySnapshot> snapshots = new ArrayList<>();
        for (NetworkDevice device : graph.getDevices()) {
            if (!isSecurityRelevant(device.getCategory())) {
                continue;
            }
            String serialized = buildDeterministicState(device);
            String hash = sha256(serialized);
            String previousHash = lastSnapshotHashes.put(device.getName(), hash);
            boolean changed = previousHash != null && !previousHash.equals(hash);

            snapshots.add(new SecuritySnapshot(
                    device.getName(),
                    device.getCategory().getDisplayName(),
                    device.getModel(),
                    device.getManagementIp() != null ? device.getManagementIp() : "--",
                    hash.substring(0, 16),
                    changed ? "Changed" : (previousHash == null ? "Baseline" : "Unchanged")
            ));
        }
        return snapshots;
    }

    private static boolean isSecurityRelevant(DeviceCategory category) {
        return category == DeviceCategory.FIREWALL
                || category == DeviceCategory.ROUTER
                || category == DeviceCategory.MULTILAYER_SWITCH;
    }

    private static String buildDeterministicState(NetworkDevice device) {
        StringBuilder sb = new StringBuilder();
        sb.append(device.getName()).append('|').append(device.getModel()).append('|').append(device.isPowerOn());
        for (NetworkInterface iface : device.getInterfaces()) {
            sb.append(';').append(iface.getName())
                    .append(':').append(iface.isPortUp())
                    .append(':').append(iface.getIpAddress());
        }
        return sb.toString();
    }

    private static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    public record SecuritySnapshot(
            String deviceName,
            String category,
            String model,
            String managementIp,
            String snapshotHashPrefix,
            String changeStatus
    ) {
    }
}
