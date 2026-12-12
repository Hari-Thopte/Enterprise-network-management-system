package com.enterprise.enms.collectors;

import com.enterprise.enms.models.NetworkMetric;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Streaming telemetry TCP server collector using ServerSocket and Socket.
 */
public class TelemetryCollector implements NetworkCollector {

    private volatile boolean running;
    private ServerSocket serverSocket;
    private Thread acceptThread;

    @Override
    public String getProtocolName() {
        return "Telemetry";
    }

    @Override
    public CollectorResult collect(String targetHost, Map<String, String> options) {
        return new CollectorResult(true, getProtocolName(),
                "TCP Telemetry server " + (running ? "listening on port " + getListeningPort() : "ready"),
                List.of(), Map.of());
    }

    public synchronized int startServer(int port, Consumer<NetworkMetric> onMetric) throws IOException {
        stopServer();
        serverSocket = new ServerSocket(port);
        serverSocket.setSoTimeout(500);
        running = true;
        int boundPort = serverSocket.getLocalPort();

        acceptThread = new Thread(() -> {
            while (running && serverSocket != null && !serverSocket.isClosed()) {
                try (Socket client = serverSocket.accept();
                     BufferedReader reader = new BufferedReader(
                             new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        NetworkMetric metric = parseTelemetryLine(line);
                        if (metric != null && onMetric != null) {
                            onMetric.accept(metric);
                        }
                    }
                } catch (IOException ignored) {
                    // Timeout or closed during shutdown.
                }
            }
        }, "enms-telemetry-tcp");
        acceptThread.setDaemon(true);
        acceptThread.start();
        return boundPort;
    }

    public synchronized void stopServer() {
        running = false;
        if (serverSocket != null && !serverSocket.isClosed()) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
                // Best-effort close.
            }
        }
        serverSocket = null;
    }

    public int getListeningPort() {
        return serverSocket != null ? serverSocket.getLocalPort() : -1;
    }

    public void sendTelemetryLine(String host, int port, String device, String metricName, double value, String unit)
            throws IOException {
        try (Socket socket = new Socket(host, port);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8)) {
            out.println(device + "|" + metricName + "|" + value + "|" + unit);
        }
    }

    public static NetworkMetric parseTelemetryLine(String line) {
        if (line == null || line.isBlank()) {
            return null;
        }
        String[] parts = line.trim().split("\\|");
        if (parts.length < 4) {
            return null;
        }
        try {
            double val = Double.parseDouble(parts[2].trim());
            return new NetworkMetric(parts[0].trim(), null, parts[1].trim(), val, parts[3].trim(), "Telemetry");
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
