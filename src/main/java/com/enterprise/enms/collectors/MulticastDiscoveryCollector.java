package com.enterprise.enms.collectors;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.MulticastSocket;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Passive multicast discovery collector (e.g., SSDP/mDNS) using MulticastSocket.
 */
public class MulticastDiscoveryCollector implements NetworkCollector {

    public static final String SSDP_GROUP = "239.255.255.250";
    public static final int SSDP_PORT = 1900;

    @Override
    public String getProtocolName() {
        return "Multicast";
    }

    @Override
    public CollectorResult collect(String groupHost, Map<String, String> options) {
        String groupIp = (groupHost == null || groupHost.isBlank()) ? SSDP_GROUP : groupHost.trim();
        int port = parseInt(options != null ? options.get("port") : null, SSDP_PORT);
        int timeoutMs = parseInt(options != null ? options.get("timeoutMs") : null, 800);

        List<String> discoveredMessages = new ArrayList<>();
        try (MulticastSocket socket = new MulticastSocket(port)) {
            socket.setSoTimeout(timeoutMs);
            InetAddress group = InetAddress.getByName(groupIp);
            InetSocketAddress groupAddr = new InetSocketAddress(group, port);
            NetworkInterface defaultIf = NetworkInterface.getByInetAddress(InetAddress.getLocalHost());

            if (defaultIf != null) {
                socket.joinGroup(groupAddr, defaultIf);
            } else {
                socket.joinGroup(groupAddr, null);
            }

            byte[] buf = new byte[1024];
            DatagramPacket packet = new DatagramPacket(buf, buf.length);
            try {
                socket.receive(packet);
                String payload = new String(packet.getData(), 0, packet.getLength(), StandardCharsets.UTF_8);
                String src = packet.getAddress() != null ? packet.getAddress().getHostAddress() : "unknown";
                discoveredMessages.add(src + ": " + payload.lines().findFirst().orElse(""));
            } catch (IOException ignored) {
                // No multicast packet arrived within the listen window.
            }

            if (defaultIf != null) {
                socket.leaveGroup(groupAddr, defaultIf);
            } else {
                socket.leaveGroup(groupAddr, null);
            }

            return new CollectorResult(
                    true,
                    getProtocolName(),
                    "Multicast group " + groupIp + ":" + port + " checked (" + discoveredMessages.size() + " packet(s))",
                    List.of(),
                    Map.of("packets", String.valueOf(discoveredMessages.size()))
            );
        } catch (IOException ex) {
            return new CollectorResult(false, getProtocolName(),
                    "Multicast check failed: " + ex.getMessage(), List.of(), Map.of());
        }
    }

    private static int parseInt(String val, int fallback) {
        if (val == null || val.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(val.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }
}
