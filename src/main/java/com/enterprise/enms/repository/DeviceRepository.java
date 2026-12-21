package com.enterprise.enms.repository;

import com.enterprise.enms.database.DatabaseConnection;
import com.enterprise.enms.models.DeviceCategory;
import com.enterprise.enms.models.NetworkConnection;
import com.enterprise.enms.models.NetworkDevice;
import com.enterprise.enms.models.NetworkGraph;
import com.enterprise.enms.models.NetworkInterface;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Persists and queries network devices, interfaces, IP records, and connections.
 */
public class DeviceRepository implements TopologyRepository {

    private final DatabaseConnection databaseConnection;

    public DeviceRepository(DatabaseConnection databaseConnection) {
        this.databaseConnection = Objects.requireNonNull(databaseConnection, "databaseConnection must not be null");
    }

    public int upsertDevice(Connection conn, NetworkDevice device) throws SQLException {
        Integer departmentId = findDepartmentId(conn, device.getDepartmentName());
        Integer existingId = findDeviceIdByName(conn, device.getName());
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());

        if (existingId != null) {
            String updateSql = """
                    UPDATE devices
                    SET device_uuid = ?, device_type = ?, model = ?, department_id = ?,
                        management_ip = ?, mac_address = ?, source = ?, power_on = ?,
                        x_coord = ?, y_coord = ?, last_seen = ?
                    WHERE device_id = ?
                    """;
            try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
                ps.setString(1, emptyToNull(device.getUuid()));
                ps.setString(2, device.getCategory().name());
                ps.setString(3, device.getModel());
                if (departmentId != null) {
                    ps.setInt(4, departmentId);
                } else {
                    ps.setNull(4, java.sql.Types.INTEGER);
                }
                ps.setString(5, device.getManagementIp());
                ps.setString(6, device.getMacAddress());
                ps.setString(7, "Packet Tracer");
                ps.setBoolean(8, device.isPowerOn());
                ps.setDouble(9, device.getXCoordinate());
                ps.setDouble(10, device.getYCoordinate());
                ps.setTimestamp(11, now);
                ps.setInt(12, existingId);
                ps.executeUpdate();
            }
            return existingId;
        }

        String insertSql = """
                INSERT INTO devices (
                    device_uuid, device_name, device_type, model, department_id,
                    management_ip, mac_address, source, power_on, x_coord, y_coord, last_seen
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement ps = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, emptyToNull(device.getUuid()));
            ps.setString(2, device.getName());
            ps.setString(3, device.getCategory().name());
            ps.setString(4, device.getModel());
            if (departmentId != null) {
                ps.setInt(5, departmentId);
            } else {
                ps.setNull(5, java.sql.Types.INTEGER);
            }
            ps.setString(6, device.getManagementIp());
            ps.setString(7, device.getMacAddress());
            ps.setString(8, "Packet Tracer");
            ps.setBoolean(9, device.isPowerOn());
            ps.setDouble(10, device.getXCoordinate());
            ps.setDouble(11, device.getYCoordinate());
            ps.setTimestamp(12, now);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }
            }
        }
        throw new SQLException("Failed to retrieve generated device_id for " + device.getName());
    }

    public int upsertInterface(Connection conn, int deviceId, NetworkInterface iface) throws SQLException {
        Integer existingId = findInterfaceId(conn, deviceId, iface.getName());
        String status = iface.isPortUp() ? "UP" : "DOWN";

        if (existingId != null) {
            String updateSql = """
                    UPDATE interfaces
                    SET interface_uuid = ?, interface_type = ?, status = ?, mac_address = ?
                    WHERE interface_id = ?
                    """;
            try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
                ps.setString(1, emptyToNull(iface.getUuid()));
                ps.setString(2, iface.getInterfaceType());
                ps.setString(3, status);
                ps.setString(4, iface.getMacAddress());
                ps.setInt(5, existingId);
                ps.executeUpdate();
            }
            return existingId;
        }

        String insertSql = """
                INSERT INTO interfaces (device_id, interface_uuid, interface_name, interface_type, status, mac_address)
                VALUES (?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement ps = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, deviceId);
            ps.setString(2, emptyToNull(iface.getUuid()));
            ps.setString(3, iface.getName());
            ps.setString(4, iface.getInterfaceType());
            ps.setString(5, status);
            ps.setString(6, iface.getMacAddress());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }
            }
        }
        throw new SQLException("Failed to retrieve generated interface_id for " + iface.getName());
    }

    public void upsertIpAddress(Connection conn, int interfaceId, NetworkInterface iface) throws SQLException {
        if (iface.getIpAddress() == null || iface.getIpAddress().isBlank()) {
            return;
        }
        String checkSql = "SELECT ip_id FROM ip_addresses WHERE interface_id = ?";
        Integer existingId = null;
        try (PreparedStatement ps = conn.prepareStatement(checkSql)) {
            ps.setInt(1, interfaceId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    existingId = rs.getInt(1);
                }
            }
        }

        String allocType = iface.isDhcpEnabled() ? "DHCP" : "Static";
        if (existingId != null) {
            String updateSql = """
                    UPDATE ip_addresses
                    SET ip_address = ?, subnet_mask = ?, allocation_type = ?, allocation_status = ?
                    WHERE ip_id = ?
                    """;
            try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
                ps.setString(1, iface.getIpAddress());
                ps.setString(2, iface.getSubnetMask());
                ps.setString(3, allocType);
                ps.setString(4, "Assigned");
                ps.setInt(5, existingId);
                ps.executeUpdate();
            }
        } else {
            String insertSql = """
                    INSERT INTO ip_addresses (interface_id, ip_address, subnet_mask, allocation_type, allocation_status)
                    VALUES (?, ?, ?, ?, ?)
                    """;
            try (PreparedStatement ps = conn.prepareStatement(insertSql)) {
                ps.setInt(1, interfaceId);
                ps.setString(2, iface.getIpAddress());
                ps.setString(3, iface.getSubnetMask());
                ps.setString(4, allocType);
                ps.setString(5, "Assigned");
                ps.executeUpdate();
            }
        }
    }

    public void upsertConnection(Connection conn, int srcIfaceId, int dstIfaceId, NetworkConnection link)
            throws SQLException {
        String checkSql = """
                SELECT connection_id FROM connections
                WHERE source_interface_id = ? AND destination_interface_id = ?
                """;
        Integer existingId = null;
        try (PreparedStatement ps = conn.prepareStatement(checkSql)) {
            ps.setInt(1, srcIfaceId);
            ps.setInt(2, dstIfaceId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    existingId = rs.getInt(1);
                }
            }
        }

        String status = link.up() ? "UP" : "DOWN";
        if (existingId != null) {
            String updateSql = "UPDATE connections SET connection_type = ?, connection_status = ? WHERE connection_id = ?";
            try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
                ps.setString(1, link.connectionType());
                ps.setString(2, status);
                ps.setInt(3, existingId);
                ps.executeUpdate();
            }
        } else {
            String insertSql = """
                    INSERT INTO connections (source_interface_id, destination_interface_id, connection_type, connection_status)
                    VALUES (?, ?, ?, ?)
                    """;
            try (PreparedStatement ps = conn.prepareStatement(insertSql)) {
                ps.setInt(1, srcIfaceId);
                ps.setInt(2, dstIfaceId);
                ps.setString(3, link.connectionType());
                ps.setString(4, status);
                ps.executeUpdate();
            }
        }
    }

    public List<NetworkDevice> findAllDevices() throws SQLException {
        String sql = """
                SELECT d.device_uuid, d.device_name, d.device_type, d.model, d.management_ip,
                       d.mac_address, d.power_on, d.x_coord, d.y_coord, dep.department_name
                FROM devices d
                LEFT JOIN departments dep ON d.department_id = dep.department_id
                ORDER BY d.device_id
                """;
        List<NetworkDevice> result = new ArrayList<>();
        try (Connection conn = databaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String typeStr = rs.getString("device_type");
                DeviceCategory category = parseCategory(typeStr);
                NetworkDevice dev = new NetworkDevice(
                        rs.getString("device_uuid"),
                        rs.getString("device_name"),
                        rs.getString("model"),
                        typeStr,
                        category
                );
                dev.setManagementIp(rs.getString("management_ip"));
                dev.setMacAddress(rs.getString("mac_address"));
                dev.setPowerOn(rs.getBoolean("power_on"));
                dev.setXCoordinate(rs.getDouble("x_coord"));
                dev.setYCoordinate(rs.getDouble("y_coord"));
                String dept = rs.getString("department_name");
                if (dept != null) {
                    dev.setDepartmentName(dept);
                }
                result.add(dev);
            }
        }
        return result;
    }

    public NetworkGraph loadNetworkGraph() throws SQLException {
        NetworkGraph graph = new NetworkGraph();
        Map<Integer, NetworkDevice> devicesById = new HashMap<>();

        String devSql = """
                SELECT d.device_id, d.device_uuid, d.device_name, d.device_type, d.model,
                       d.management_ip, d.mac_address, d.power_on, d.x_coord, d.y_coord,
                       dep.department_name
                FROM devices d
                LEFT JOIN departments dep ON d.department_id = dep.department_id
                ORDER BY d.device_id
                """;
        String ifaceSql = """
                SELECT i.interface_id, i.device_id, i.interface_uuid, i.interface_name,
                       i.interface_type, i.status, i.mac_address,
                       ip.ip_address, ip.subnet_mask, ip.allocation_type
                FROM interfaces i
                LEFT JOIN ip_addresses ip ON i.interface_id = ip.interface_id
                ORDER BY i.interface_id
                """;
        String connSql = """
                SELECT c.connection_id, c.connection_type, c.connection_status,
                       d1.device_name AS src_dev, i1.interface_name AS src_if,
                       d2.device_name AS dst_dev, i2.interface_name AS dst_if
                FROM connections c
                JOIN interfaces i1 ON c.source_interface_id = i1.interface_id
                JOIN devices d1 ON i1.device_id = d1.device_id
                JOIN interfaces i2 ON c.destination_interface_id = i2.interface_id
                JOIN devices d2 ON i2.device_id = d2.device_id
                """;

        try (Connection conn = databaseConnection.getConnection()) {
            try (PreparedStatement ps = conn.prepareStatement(devSql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String typeStr = rs.getString("device_type");
                    NetworkDevice dev = new NetworkDevice(
                            rs.getString("device_uuid"),
                            rs.getString("device_name"),
                            rs.getString("model"),
                            typeStr,
                            parseCategory(typeStr)
                    );
                    dev.setManagementIp(rs.getString("management_ip"));
                    dev.setMacAddress(rs.getString("mac_address"));
                    dev.setPowerOn(rs.getBoolean("power_on"));
                    dev.setXCoordinate(rs.getDouble("x_coord"));
                    dev.setYCoordinate(rs.getDouble("y_coord"));
                    String dept = rs.getString("department_name");
                    if (dept != null) {
                        dev.setDepartmentName(dept);
                    }
                    devicesById.put(rs.getInt("device_id"), dev);
                    graph.addDevice(dev);
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(ifaceSql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    NetworkDevice dev = devicesById.get(rs.getInt("device_id"));
                    if (dev == null) {
                        continue;
                    }
                    NetworkInterface iface = new NetworkInterface(
                            rs.getString("interface_uuid"),
                            rs.getString("interface_name"),
                            rs.getString("interface_type")
                    );
                    iface.setPortUp("UP".equalsIgnoreCase(rs.getString("status")));
                    iface.setMacAddress(rs.getString("mac_address"));
                    iface.setIpAddress(rs.getString("ip_address"));
                    iface.setSubnetMask(rs.getString("subnet_mask"));
                    iface.setDhcpEnabled("DHCP".equalsIgnoreCase(rs.getString("allocation_type")));
                    dev.addInterface(iface);
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(connSql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    graph.addConnection(new NetworkConnection(
                            "db-conn-" + rs.getInt("connection_id"),
                            rs.getString("src_dev"),
                            rs.getString("src_if"),
                            rs.getString("dst_dev"),
                            rs.getString("dst_if"),
                            rs.getString("connection_type"),
                            "UP".equalsIgnoreCase(rs.getString("connection_status"))
                    ));
                }
            }
        }
        return graph;
    }

    public int countDevices() throws SQLException {
        return queryCount("SELECT COUNT(*) FROM devices");
    }

    public int countConnections() throws SQLException {
        return queryCount("SELECT COUNT(*) FROM connections");
    }

    private int queryCount(String sql) throws SQLException {
        try (Connection conn = databaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private Integer findDeviceIdByName(Connection conn, String name) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT device_id FROM devices WHERE device_name = ?")) {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : null;
            }
        }
    }

    private Integer findInterfaceId(Connection conn, int deviceId, String ifaceName) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT interface_id FROM interfaces WHERE device_id = ? AND interface_name = ?")) {
            ps.setInt(1, deviceId);
            ps.setString(2, ifaceName);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : null;
            }
        }
    }

    private Integer findDepartmentId(Connection conn, String deptName) throws SQLException {
        if (deptName == null || deptName.isBlank()) {
            return null;
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT department_id FROM departments WHERE department_name = ?")) {
            ps.setString(1, deptName);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : null;
            }
        }
    }

    private static DeviceCategory parseCategory(String value) {
        if (value == null) {
            return DeviceCategory.OTHER;
        }
        try {
            return DeviceCategory.valueOf(value);
        } catch (IllegalArgumentException ex) {
            return DeviceCategory.OTHER;
        }
    }

    private static String emptyToNull(String value) {
        return (value == null || value.isBlank()) ? null : value;
    }
}
