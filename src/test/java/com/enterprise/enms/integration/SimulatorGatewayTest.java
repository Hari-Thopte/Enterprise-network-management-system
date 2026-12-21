package com.enterprise.enms.integration;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SimulatorGatewayTest {

    @Test
    void factoryReturnsNoOpWhenDisabledViaEnv() {
        SimulatorGateway gateway = SimulatorGatewayFactory.create(Map.of(SimulatorGatewayFactory.ENV_PT_ENABLED, "false"));
        assertFalse(gateway.isAvailable());
        assertEquals(PtmpConnectionState.NOT_CONNECTED, gateway.getConnectionState());
        assertThrows(IOException.class, () -> gateway.connect("127.0.0.1", 39000, "app", "sec"));
        assertThrows(IOException.class, gateway::discoverTopology);
    }

    @Test
    void noOpGatewayRejectsInvalidProbeInputs() {
        NoOpSimulatorGateway gateway = new NoOpSimulatorGateway("disabled");
        assertThrows(IllegalArgumentException.class, () -> gateway.probeTcp("   ", 39000));
        assertThrows(IllegalArgumentException.class, () -> gateway.probeTcp("127.0.0.1", 0));
        assertThrows(IllegalArgumentException.class, () -> gateway.probeTcp("127.0.0.1", 70000));
    }
}
