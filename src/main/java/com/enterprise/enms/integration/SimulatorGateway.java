package com.enterprise.enms.integration;

import com.enterprise.enms.models.NetworkGraph;

import java.io.IOException;

/**
 * Abstraction for optional simulator IPC integration (e.g. Cisco Packet Tracer PTMP).
 * Allows ENMS to compile and run cleanly when simulator libraries are not installed.
 */
public interface SimulatorGateway {

    boolean isAvailable();

    PtmpConnectionState getConnectionState();

    String getStatusDetail();

    boolean probeTcp(String host, int port);

    void connect(String host, int port, String appId, String authSecret) throws IOException;

    void disconnect();

    NetworkGraph discoverTopology() throws IOException;
}
