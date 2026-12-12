package com.enterprise.enms.integration;

import com.enterprise.enms.models.NetworkDevice;
import com.enterprise.enms.models.NetworkGraph;

import java.io.IOException;

/**
 * CLI diagnostic runner to verify authenticated PTMP connection and full topology discovery.
 */
public class PtmpCliDiagnostic {

    public static void main(String[] args) {
        String host = args.length > 0 ? args[0] : PacketTracerConnection.DEFAULT_HOST;
        int port = args.length > 1 ? Integer.parseInt(args[1]) : PacketTracerConnection.DEFAULT_PORT;
        String appId = args.length > 2 ? args[2] : "com.enterprise.enms";
        String secret = args.length > 3 ? args[3] : "cisco";

        PacketTracerConnection conn = new PacketTracerConnection();
        PacketTracerAdapter adapter = new PacketTracerAdapter(conn);

        System.out.println("TCP probe " + host + ":" + port + " -> " + adapter.probeTcp(host, port));
        try {
            adapter.connect(host, port, appId, secret);
            System.out.println("State: " + adapter.getConnectionState() + " | " + adapter.getStatusDetail());

            NetworkGraph graph = adapter.discoverTopology();
            System.out.println("Discovered graph: " + graph.getDeviceCount()
                    + " devices, " + graph.getConnectionCount() + " connections");

            int count = 0;
            for (NetworkDevice dev : graph.getDevices()) {
                if (count++ >= 15) {
                    break;
                }
                System.out.printf("  - %-22s | %-18s | %-12s | IP=%-15s | ports=%d | neighbors=%d%n",
                        dev.getName(),
                        dev.getCategory().getDisplayName(),
                        dev.getModel(),
                        dev.getManagementIp() != null ? dev.getManagementIp() : "--",
                        dev.getInterfaceCount(),
                        graph.getNeighbors(dev.getName()).size());
            }
        } catch (IOException ex) {
            System.err.println("Failed (" + adapter.getConnectionState() + "): " + ex.getMessage());
            ex.printStackTrace(System.err);
            System.exit(1);
        } finally {
            adapter.disconnect();
        }
    }
}
