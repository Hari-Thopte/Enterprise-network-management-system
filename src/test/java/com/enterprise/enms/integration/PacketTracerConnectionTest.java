package com.enterprise.enms.integration;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PacketTracerConnectionTest {

    @Test
    void initialStateIsNotConnected() {
        PacketTracerConnection conn = new PacketTracerConnection();
        assertEquals(PtmpConnectionState.NOT_CONNECTED, conn.getState());
        assertFalse(conn.isEstablished());
    }

    @Test
    void probeTcpRejectsInvalidPort() {
        PacketTracerConnection conn = new PacketTracerConnection();
        assertThrows(IllegalArgumentException.class, () -> conn.probeTcpPort("127.0.0.1", 0));
        assertThrows(IllegalArgumentException.class, () -> conn.probeTcpPort("127.0.0.1", 70000));
    }

    @Test
    void probeTcpRejectsBlankHost() {
        PacketTracerConnection conn = new PacketTracerConnection();
        assertThrows(IllegalArgumentException.class, () -> conn.probeTcpPort("   ", 39000));
    }

    @Test
    void fetchTopologyWithoutSessionFailsCleanly() {
        PacketTracerAdapter adapter = new PacketTracerAdapter(new PacketTracerConnection());
        assertThrows(java.io.IOException.class, adapter::fetchTopologySummary);
    }
}
