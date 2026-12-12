package com.enterprise.enms.services;

import com.enterprise.enms.database.DatabaseConnection;
import com.enterprise.enms.models.NetworkConnection;
import com.enterprise.enms.models.NetworkDevice;
import com.enterprise.enms.models.NetworkGraph;
import com.enterprise.enms.models.NetworkInterface;
import com.enterprise.enms.repository.DeviceRepository;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Imports a discovered {@link NetworkGraph} into the persistent relational database.
 */
public class InventoryImportService {

    private final DatabaseConnection databaseConnection;
    private final DeviceRepository deviceRepository;

    public InventoryImportService(DatabaseConnection databaseConnection, DeviceRepository deviceRepository) {
        this.databaseConnection = Objects.requireNonNull(databaseConnection, "databaseConnection must not be null");
        this.deviceRepository = Objects.requireNonNull(deviceRepository, "deviceRepository must not be null");
    }

    public ImportResult importTopology(NetworkGraph graph) throws SQLException {
        Objects.requireNonNull(graph, "graph must not be null");
        int devicesSaved = 0;
        int interfacesSaved = 0;
        int ipsSaved = 0;
        int connectionsSaved = 0;

        Map<String, Integer> interfaceIdsByKey = new HashMap<>();

        try (Connection conn = databaseConnection.getConnection()) {
            boolean originalAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                for (NetworkDevice device : graph.getDevices()) {
                    int deviceId = deviceRepository.upsertDevice(conn, device);
                    devicesSaved++;

                    for (NetworkInterface iface : device.getInterfaces()) {
                        int ifaceId = deviceRepository.upsertInterface(conn, deviceId, iface);
                        interfacesSaved++;
                        interfaceIdsByKey.put(ifaceKey(device.getName(), iface.getName()), ifaceId);

                        if (iface.getIpAddress() != null && !iface.getIpAddress().isBlank()) {
                            deviceRepository.upsertIpAddress(conn, ifaceId, iface);
                            ipsSaved++;
                        }
                    }
                }

                for (NetworkConnection link : graph.getConnections()) {
                    Integer srcId = interfaceIdsByKey.get(ifaceKey(link.sourceDeviceName(), link.sourceInterfaceName()));
                    Integer dstId = interfaceIdsByKey.get(ifaceKey(link.destinationDeviceName(), link.destinationInterfaceName()));
                    if (srcId != null && dstId != null) {
                        deviceRepository.upsertConnection(conn, srcId, dstId, link);
                        connectionsSaved++;
                    }
                }

                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(originalAutoCommit);
            }
        }

        return new ImportResult(devicesSaved, interfacesSaved, ipsSaved, connectionsSaved);
    }

    private static String ifaceKey(String deviceName, String ifaceName) {
        return deviceName + "::" + ifaceName;
    }

    public record ImportResult(int devicesSaved, int interfacesSaved, int ipsSaved, int connectionsSaved) {
    }
}
