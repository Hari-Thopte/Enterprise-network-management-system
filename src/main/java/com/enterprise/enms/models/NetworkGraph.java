package com.enterprise.enms.models;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Graph representation G = (V, E) of the discovered enterprise network.
 */
public class NetworkGraph {

    private final Map<String, NetworkDevice> devicesByName = new LinkedHashMap<>();
    private final List<NetworkConnection> connections = new ArrayList<>();
    private final Map<String, Set<String>> adjacency = new LinkedHashMap<>();

    public void addDevice(NetworkDevice device) {
        if (device == null || device.getName() == null) {
            return;
        }
        devicesByName.put(device.getName(), device);
        adjacency.computeIfAbsent(device.getName(), k -> new LinkedHashSet<>());
    }

    public boolean addConnection(NetworkConnection connection) {
        if (connection == null) {
            return false;
        }
        String src = connection.sourceDeviceName();
        String dst = connection.destinationDeviceName();
        if (!devicesByName.containsKey(src) || !devicesByName.containsKey(dst)) {
            return false;
        }
        connections.add(connection);
        adjacency.get(src).add(dst);
        adjacency.get(dst).add(src);
        return true;
    }

    public Collection<NetworkDevice> getDevices() {
        return Collections.unmodifiableCollection(devicesByName.values());
    }

    public List<NetworkConnection> getConnections() {
        return Collections.unmodifiableList(connections);
    }

    public Optional<NetworkDevice> getDeviceByName(String name) {
        return Optional.ofNullable(devicesByName.get(name));
    }

    public Set<String> getNeighbors(String deviceName) {
        return Collections.unmodifiableSet(adjacency.getOrDefault(deviceName, Set.of()));
    }

    public int getDeviceCount() {
        return devicesByName.size();
    }

    public int getConnectionCount() {
        return connections.size();
    }
}
