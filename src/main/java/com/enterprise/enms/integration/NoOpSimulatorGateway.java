package com.enterprise.enms.integration;

import com.enterprise.enms.models.NetworkGraph;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;

/**
 * Fallback {@link SimulatorGateway} used when Cisco Packet Tracer IPC is disabled
 * or the PT framework JAR is not present on the classpath.
 */
public class NoOpSimulatorGateway implements SimulatorGateway {

    private final String reason;

    public NoOpSimulatorGateway(String reason) {
        this.reason = reason != null ? reason : "Packet Tracer integration is disabled";
    }

    @Override
    public boolean isAvailable() {
        return false;
    }

    @Override
    public PtmpConnectionState getConnectionState() {
        return PtmpConnectionState.NOT_CONNECTED;
    }

    @Override
    public String getStatusDetail() {
        return reason;
    }

    @Override
    public boolean probeTcp(String host, int port) {
        if (host == null || host.isBlank() || port < 1 || port > 65535) {
            throw new IllegalArgumentException("Invalid host or port");
        }
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host.trim(), port), 2000);
            return true;
        } catch (IOException ex) {
            return false;
        }
    }

    @Override
    public void connect(String host, int port, String appId, String authSecret) throws IOException {
        throw new IOException(reason);
    }

    @Override
    public void disconnect() {
        // No-op when simulator integration is inactive.
    }

    @Override
    public NetworkGraph discoverTopology() throws IOException {
        throw new IOException(reason);
    }
}
