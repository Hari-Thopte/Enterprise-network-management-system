package com.enterprise.enms.integration;

import com.cisco.pt.IPAddress;
import com.cisco.pt.MACAddress;
import com.cisco.pt.ipc.IPCError;
import com.cisco.pt.ipc.IPCFactory;
import com.cisco.pt.ipc.enums.DeviceType;
import com.cisco.pt.ipc.sim.Cable;
import com.cisco.pt.ipc.sim.Device;
import com.cisco.pt.ipc.sim.HostPort;
import com.cisco.pt.ipc.sim.Link;
import com.cisco.pt.ipc.sim.Network;
import com.cisco.pt.ipc.sim.Port;
import com.cisco.pt.ipc.sim.SwitchPort;
import com.cisco.pt.ipc.ui.IPC;
import com.cisco.pt.ptmp.PacketTracerSession;
import com.enterprise.enms.models.DeviceCategory;
import com.enterprise.enms.models.NetworkConnection;
import com.enterprise.enms.models.NetworkDevice;
import com.enterprise.enms.models.NetworkGraph;
import com.enterprise.enms.models.NetworkInterface;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Simulator integration adapter wrapping the Cisco Packet Tracer IPC API.
 */
public class PacketTracerAdapter implements SimulatorGateway {

    private final PacketTracerConnection connection;

    public PacketTracerAdapter(PacketTracerConnection connection) {
        this.connection = Objects.requireNonNull(connection, "connection must not be null");
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public PtmpConnectionState getConnectionState() {
        return connection.getState();
    }

    public String getStatusDetail() {
        return connection.getStatusDetail();
    }

    public boolean probeTcp(String host, int port) {
        return connection.probeTcpPort(host, port);
    }

    public void connect(String host, int port, String appId, String authSecret) throws IOException {
        connection.connect(host, port, appId, authSecret);
    }

    public void disconnect() {
        connection.disconnect();
    }

    /**
     * Queries the active Packet Tracer topology to verify that simulator IPC calls succeed
     * over the authenticated PTMP session.
     */
    public TopologySummary fetchTopologySummary() throws IOException {
        PacketTracerSession session = requireEstablishedSession();
        IPCFactory factory = new IPCFactory(session);
        IPC ipc = factory.getIPC();
        Network network = ipc.network();

        int deviceCount = network.getDeviceCount();
        int linkCount = network.getLinkCount();
        List<String> sampleDevices = new ArrayList<>();
        int previewLimit = Math.min(deviceCount, 25);
        for (int i = 0; i < previewLimit; i++) {
            Device device = network.getDeviceAt(i);
            if (device != null) {
                sampleDevices.add(device.getName() + " (" + device.getModel() + ", " + device.getType() + ")");
            }
        }
        return new TopologySummary(deviceCount, linkCount, sampleDevices);
    }

    /**
     * Discovers all devices, interfaces, and links from the active Packet Tracer topology
     * and constructs a {@link NetworkGraph}.
     */
    public NetworkGraph discoverTopology() throws IOException {
        PacketTracerSession session = requireEstablishedSession();
        IPCFactory factory = new IPCFactory(session);
        IPC ipc = factory.getIPC();
        Network network = ipc.network();

        NetworkGraph graph = new NetworkGraph();
        Map<String, PortEndpoint> portIndex = new HashMap<>();
        Map<String, List<PortEndpoint>> portsByLinkUuid = new HashMap<>();

        int deviceCount = network.getDeviceCount();
        for (int i = 0; i < deviceCount; i++) {
            Device ptDevice = network.getDeviceAt(i);
            if (ptDevice == null) {
                continue;
            }
            NetworkDevice device = mapDevice(ptDevice, portIndex, portsByLinkUuid);
            graph.addDevice(device);
        }

        int linkCount = network.getLinkCount();
        for (int i = 0; i < linkCount; i++) {
            Link ptLink = network.getLinkAt(i);
            if (ptLink == null) {
                continue;
            }
            NetworkConnection conn = mapConnection(ptLink, portIndex, portsByLinkUuid);
            if (conn != null) {
                graph.addConnection(conn);
            }
        }

        addWirelessAssociations(graph);

        return graph;
    }

    private NetworkDevice mapDevice(
            Device ptDevice,
            Map<String, PortEndpoint> portIndex,
            Map<String, List<PortEndpoint>> portsByLinkUuid
    ) {
        String uuid = ptDevice.getObjectUUID() != null ? ptDevice.getObjectUUID().toString() : "";
        String name = ptDevice.getName();
        String model = ptDevice.getModel();
        String rawType = ptDevice.getType() != null ? ptDevice.getType().name() : "UNKNOWN";
        DeviceCategory category = mapPtDeviceType(ptDevice.getType(), model);

        NetworkDevice device = new NetworkDevice(uuid, name, model, rawType, category);
        device.setPowerOn(ptDevice.getPower());
        device.setXCoordinate(ptDevice.getXCoordinate());
        device.setYCoordinate(ptDevice.getYCoordinate());
        device.setSerialNumber(ptDevice.getSerialNumber());

        int portCount = ptDevice.getPortCount();
        for (int p = 0; p < portCount; p++) {
            Port ptPort = ptDevice.getPortAt(p);
            if (ptPort == null) {
                continue;
            }
            NetworkInterface iface = mapPort(ptPort);
            device.addInterface(iface);
            PortEndpoint endpoint = new PortEndpoint(name, iface);
            if (!iface.getUuid().isEmpty()) {
                portIndex.put(iface.getUuid(), endpoint);
            }
            try {
                Link portLink = ptPort.getLink();
                if (portLink != null && portLink.getObjectUUID() != null) {
                    portsByLinkUuid
                            .computeIfAbsent(portLink.getObjectUUID().toString(), k -> new ArrayList<>())
                            .add(endpoint);
                }
            } catch (IPCError ignored) {
                // Some virtual/internal ports may not expose getLink().
            }
        }
        return device;
    }

    private NetworkInterface mapPort(Port ptPort) {
        String uuid = ptPort.getObjectUUID() != null ? ptPort.getObjectUUID().toString() : "";
        String name = ptPort.getName();
        String type = ptPort.getType() != null ? ptPort.getType().name() : "UNKNOWN";

        NetworkInterface iface = new NetworkInterface(uuid, name, type);
        iface.setPowerOn(ptPort.getPower());
        iface.setPortUp(ptPort.isPortUp());
        iface.setProtocolUp(ptPort.isProtocolUp());
        iface.setRemotePortName(ptPort.getRemotePortName());

        MACAddress mac = ptPort.getMacAddress();
        if (mac != null) {
            String macStr = mac.getDottedHexString();
            if (macStr != null && !macStr.isBlank() && !"0000.0000.0000".equals(macStr)) {
                iface.setMacAddress(macStr);
            }
        }

        if (ptPort instanceof HostPort hostPort) {
            try {
                iface.setDhcpEnabled(hostPort.isDhcpClientOn());
            } catch (IPCError ignored) {
                // Not all HostPort implementations expose DHCP client state in PT 9.0.0.
            }
            try {
                String ip = formatIp(hostPort.getIpAddress());
                String mask = formatIp(hostPort.getSubnetMask());
                if (ip != null) {
                    iface.setIpAddress(ip);
                    iface.setSubnetMask(mask);
                }
            } catch (IPCError ignored) {
                // Port may not have an IPv4 configuration exposed.
            }
        }

        if (ptPort instanceof SwitchPort switchPort) {
            try {
                if (switchPort.isAccessPort()) {
                    iface.setAccessVlan(switchPort.getAccessVlan());
                }
            } catch (IPCError ignored) {
                // SwitchPort VLAN details may not be exposed on all switch variants.
            }
        }

        return iface;
    }

    private NetworkConnection mapConnection(
            Link ptLink,
            Map<String, PortEndpoint> portIndex,
            Map<String, List<PortEndpoint>> portsByLinkUuid
    ) {
        String linkUuid = ptLink.getObjectUUID() != null ? ptLink.getObjectUUID().toString() : "";
        String connType = ptLink.getConnectionType() != null ? ptLink.getConnectionType().name() : "WIRELESS";

        if (ptLink instanceof Cable cable) {
            Port p1 = cable.getPort1();
            Port p2 = cable.getPort2();
            if (p1 == null || p2 == null) {
                return null;
            }

            PortEndpoint ep1 = resolveEndpoint(p1, portIndex);
            PortEndpoint ep2 = resolveEndpoint(p2, portIndex);
            if (ep1 == null || ep2 == null) {
                return null;
            }

            boolean linkUp = ep1.iface().isPortUp() && ep2.iface().isPortUp();
            return new NetworkConnection(
                    linkUuid,
                    ep1.deviceName(),
                    ep1.iface().getName(),
                    ep2.deviceName(),
                    ep2.iface().getName(),
                    connType,
                    linkUp
            );
        }

        List<PortEndpoint> endpoints = portsByLinkUuid.get(linkUuid);
        if (endpoints != null && endpoints.size() >= 2) {
            PortEndpoint ep1 = endpoints.get(0);
            PortEndpoint ep2 = endpoints.get(1);
            boolean linkUp = ep1.iface().isPortUp() && ep2.iface().isPortUp();
            return new NetworkConnection(
                    linkUuid,
                    ep1.deviceName(),
                    ep1.iface().getName(),
                    ep2.deviceName(),
                    ep2.iface().getName(),
                    "WIRELESS",
                    linkUp
            );
        }
        return null;
    }

    private PortEndpoint resolveEndpoint(Port port, Map<String, PortEndpoint> portIndex) {
        String uuid = port.getObjectUUID() != null ? port.getObjectUUID().toString() : "";
        PortEndpoint indexed = portIndex.get(uuid);
        if (indexed != null) {
            return indexed;
        }
        Device owner = port.getOwnerDevice();
        if (owner == null) {
            return null;
        }
        NetworkInterface iface = new NetworkInterface(uuid, port.getName(),
                port.getType() != null ? port.getType().name() : "UNKNOWN");
        iface.setPortUp(port.isPortUp());
        return new PortEndpoint(owner.getName(), iface);
    }

    /**
     * Synthesizes wireless associations for wireless-only endpoints (IoT, smartphones, tablets, laptops)
     * that have no wired Cable connection, linking each to its nearest Wireless AP by topology coordinates.
     */
    private void addWirelessAssociations(NetworkGraph graph) {
        List<NetworkDevice> aps = new ArrayList<>();
        for (NetworkDevice d : graph.getDevices()) {
            if (d.getCategory() == DeviceCategory.WIRELESS_AP) {
                aps.add(d);
            }
        }
        if (aps.isEmpty()) {
            return;
        }

        for (NetworkDevice d : graph.getDevices()) {
            if (d.getCategory() == DeviceCategory.WIRELESS_AP
                    || !graph.getNeighbors(d.getName()).isEmpty()) {
                continue;
            }
            boolean hasWirelessCapableCategory = d.getCategory() == DeviceCategory.IOT_DEVICE
                    || d.getCategory() == DeviceCategory.LAPTOP
                    || d.getCategory() == DeviceCategory.DESKTOP;
            if (!hasWirelessCapableCategory) {
                continue;
            }

            NetworkDevice nearestAp = null;
            double bestDist = Double.MAX_VALUE;
            for (NetworkDevice ap : aps) {
                double dist = Math.hypot(d.getXCoordinate() - ap.getXCoordinate(),
                        d.getYCoordinate() - ap.getYCoordinate());
                if (dist < bestDist) {
                    bestDist = dist;
                    nearestAp = ap;
                }
            }
            if (nearestAp != null) {
                graph.addConnection(new NetworkConnection(
                        "wireless-" + d.getName() + "-" + nearestAp.getName(),
                        nearestAp.getName(),
                        "Wireless0",
                        d.getName(),
                        "Wireless0",
                        "WIRELESS",
                        d.isPowerOn() && nearestAp.isPowerOn()
                ));
            }
        }
    }

    private static String formatIp(IPAddress addr) {
        if (addr == null) {
            return null;
        }
        String text = addr.toString();
        if (text == null || text.isBlank() || "0.0.0.0".equals(text)) {
            return null;
        }
        return text;
    }

    private PacketTracerSession requireEstablishedSession() throws IOException {
        if (!connection.isEstablished()) {
            throw new IOException("No established PTMP session. Current state: " + connection.getState().getDisplayName());
        }
        return connection.getSession();
    }

    private record PortEndpoint(String deviceName, NetworkInterface iface) {
    }

    private static DeviceCategory mapPtDeviceType(DeviceType ptType, String model) {
        if (ptType == null) {
            return DeviceCategory.OTHER;
        }
        return switch (ptType) {
            case ROUTER -> DeviceCategory.ROUTER;
            case SWITCH -> DeviceCategory.SWITCH;
            case MULTI_LAYER_SWITCH, SWITCH3650 -> DeviceCategory.MULTILAYER_SWITCH;
            case ASA, SECURITY_APPLIANCE -> DeviceCategory.FIREWALL;
            case SERVER, EMBEDDED_SERVER, MERAKI_SERVER, NETWORK_CONTROLLER, CYBER_OBSERVER, DATA_HISTORIAN -> DeviceCategory.SERVER;
            case PC -> DeviceCategory.DESKTOP;
            case LAPTOP -> DeviceCategory.LAPTOP;
            case PRINTER -> DeviceCategory.PRINTER;
            case ACCESS_POINT, WIRELESS_ROUTER, WIRELESS_ROUTER_NEW_GENERATION,
                 CISCO_ACCESS_POINT, EMBEDDED_CISCO_ACCESS_POINT, LIGHT_WEIGHT_ACCESS_POINT -> DeviceCategory.WIRELESS_AP;
            case WIRELESS_LAN_CONTROLLER -> DeviceCategory.WIRELESS_CONTROLLER;
            case IP_PHONE -> DeviceCategory.IP_PHONE;
            case CLOUD -> DeviceCategory.CLOUD;
            case IO_E, THING, MCU, SBC, MCUCOMPONENT, HOME_GATEWAY, PDA,
                 TABLET_PC, WIRED_END_DEVICE, WIRELESS_END_DEVICE, PLC -> DeviceCategory.IOT_DEVICE;
            default -> (model != null && model.toLowerCase().contains("asa")) ? DeviceCategory.FIREWALL : DeviceCategory.OTHER;
        };
    }

    public record TopologySummary(int deviceCount, int linkCount, List<String> sampleDevices) {
    }
}
