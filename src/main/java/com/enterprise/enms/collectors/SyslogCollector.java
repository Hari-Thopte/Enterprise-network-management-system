package com.enterprise.enms.collectors;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * UDP Syslog receiver and parser using DatagramSocket and DatagramPacket.
 */
public class SyslogCollector implements NetworkCollector {

    private volatile boolean running;
    private DatagramSocket serverSocket;
    private Thread listenerThread;

    @Override
    public String getProtocolName() {
        return "Syslog";
    }

    @Override
    public CollectorResult collect(String targetHost, Map<String, String> options) {
        return new CollectorResult(true, "Syslog",
                "UDP Syslog listener " + (running ? "running on port " + getListeningPort() : "ready"),
                List.of(), Map.of());
    }

    public synchronized int startListening(int port, Consumer<ParsedSyslogEvent> onEvent) throws IOException {
        stopListening();
        serverSocket = new DatagramSocket(port);
        serverSocket.setSoTimeout(500);
        running = true;
        int boundPort = serverSocket.getLocalPort();

        listenerThread = new Thread(() -> {
            byte[] buf = new byte[2048];
            while (running && serverSocket != null && !serverSocket.isClosed()) {
                DatagramPacket packet = new DatagramPacket(buf, buf.length);
                try {
                    serverSocket.receive(packet);
                    String msg = new String(packet.getData(), 0, packet.getLength(), StandardCharsets.UTF_8);
                    String srcIp = packet.getAddress() != null ? packet.getAddress().getHostAddress() : "unknown";
                    if (onEvent != null) {
                        onEvent.accept(parseSyslogLine(srcIp, msg));
                    }
                } catch (IOException ignored) {
                    // Timeout or socket closed during shutdown.
                }
            }
        }, "enms-syslog-udp");
        listenerThread.setDaemon(true);
        listenerThread.start();
        return boundPort;
    }

    public synchronized void stopListening() {
        running = false;
        if (serverSocket != null && !serverSocket.isClosed()) {
            serverSocket.close();
        }
        serverSocket = null;
    }

    public int getListeningPort() {
        return serverSocket != null ? serverSocket.getLocalPort() : -1;
    }

    public void sendUdpSyslog(String host, int port, String message) throws IOException {
        byte[] data = message.getBytes(StandardCharsets.UTF_8);
        try (DatagramSocket client = new DatagramSocket()) {
            DatagramPacket packet = new DatagramPacket(data, data.length, InetAddress.getByName(host), port);
            client.send(packet);
        }
    }

    public ParsedSyslogEvent parseSyslogLine(String sourceIp, String rawLine) {
        String line = rawLine != null ? rawLine.trim() : "";
        String upper = line.toUpperCase();
        String severity = (upper.contains("ERR") || upper.contains("FAIL") || upper.contains("CRIT"))
                ? "HIGH" : "LOW";
        return new ParsedSyslogEvent(sourceIp, severity, line);
    }

    public record ParsedSyslogEvent(String sourceIp, String severity, String message) {
    }
}
