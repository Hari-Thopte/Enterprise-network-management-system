package com.enterprise.enms.models;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NetworkGraphTest {

    @Test
    void buildsGraphAndAdjacencyCorrectly() {
        NetworkGraph graph = new NetworkGraph();
        NetworkDevice r0 = new NetworkDevice("u1", "Router0", "2911", "ROUTER", DeviceCategory.ROUTER);
        NetworkDevice sw0 = new NetworkDevice("u2", "Switch0", "2960-24TT", "SWITCH", DeviceCategory.SWITCH);
        graph.addDevice(r0);
        graph.addDevice(sw0);

        boolean added = graph.addConnection(
                new NetworkConnection("l1", "Router0", "GigabitEthernet0/0", "Switch0", "FastEthernet0/1", "ETHERNET_STRAIGHT", true));

        assertTrue(added);
        assertEquals(2, graph.getDeviceCount());
        assertEquals(1, graph.getConnectionCount());
        assertTrue(graph.getNeighbors("Router0").contains("Switch0"));
        assertTrue(graph.getNeighbors("Switch0").contains("Router0"));
    }

    @Test
    void rejectsConnectionWithMissingEndpoint() {
        NetworkGraph graph = new NetworkGraph();
        graph.addDevice(new NetworkDevice("u1", "Router0", "2911", "ROUTER", DeviceCategory.ROUTER));

        boolean added = graph.addConnection(
                new NetworkConnection("l1", "Router0", "Gi0/0", "MissingSwitch", "Fa0/1", "ETHERNET", true));

        assertFalse(added);
        assertEquals(0, graph.getConnectionCount());
    }

    @Test
    void deviceCategoriesHaveExpectedDisplayNames() {
        assertEquals("Router", DeviceCategory.ROUTER.getDisplayName());
        assertEquals("Firewall", DeviceCategory.FIREWALL.getDisplayName());
        assertEquals("Multilayer Switch", DeviceCategory.MULTILAYER_SWITCH.getDisplayName());
        assertEquals("Wireless Controller", DeviceCategory.WIRELESS_CONTROLLER.getDisplayName());
        assertEquals("IoT Device", DeviceCategory.IOT_DEVICE.getDisplayName());
    }
}
