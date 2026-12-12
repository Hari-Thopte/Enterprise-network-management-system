package com.enterprise.enms.integration;

import com.cisco.pt.impl.OptionsManager;
import com.cisco.pt.ptmp.ConnectionNegotiationProperties;
import com.cisco.pt.ptmp.PacketTracerSession;
import com.cisco.pt.ptmp.PacketTracerSessionFactory;
import com.cisco.pt.ptmp.impl.PacketTracerSessionFactoryImpl;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Objects;

/**
 * Manages the TCP diagnostic probe and authenticated PTMP session lifecycle
 * with Cisco Packet Tracer 9.0.0.
 */
public class PacketTracerConnection {

    public static final String DEFAULT_HOST = "127.0.0.1";
    public static final int DEFAULT_PORT = 39000;
    private static final int TCP_PROBE_TIMEOUT_MS = 2000;

    private volatile PtmpConnectionState state = PtmpConnectionState.NOT_CONNECTED;
    private volatile String statusDetail = "No active connection";
    private PacketTracerSession session;

    public PtmpConnectionState getState() {
        return state;
    }

    public String getStatusDetail() {
        return statusDetail;
    }

    public synchronized boolean isEstablished() {
        return session != null && session.connection() != null
                && session.isConnected() && session.isIpcReady()
                && state == PtmpConnectionState.ESTABLISHED;
    }

    public synchronized PacketTracerSession getSession() {
        return session;
    }

    /**
     * Preliminary TCP reachability check on the Packet Tracer IPC port.
     * Note: A successful TCP probe does not prove PTMP negotiation or authentication.
     */
    public boolean probeTcpPort(String host, int port) {
        validateEndpoint(host, port);
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), TCP_PROBE_TIMEOUT_MS);
            return true;
        } catch (IOException ex) {
            return false;
        }
    }

    /**
     * Opens a PTMP session using default framework negotiation properties.
     */
    public synchronized PacketTracerSession connect(String host, int port) throws IOException {
        return connect(host, port, null, null);
    }

    /**
     * Opens and authenticates a PTMP session with Cisco Packet Tracer.
     *
     * @param host       Packet Tracer host (e.g. 127.0.0.1)
     * @param port       Packet Tracer IPC port (default 39000)
     * @param appId      Optional ExApp identifier; if blank, framework defaults are used
     * @param authSecret Optional ExApp secret; if blank, framework defaults are used
     * @return the established {@link PacketTracerSession}
     */
    public synchronized PacketTracerSession connect(String host, int port, String appId, String authSecret)
            throws IOException {
        validateEndpoint(host, port);
        disconnect();

        state = PtmpConnectionState.CONNECTING;
        statusDetail = "Opening TCP connection to " + host + ":" + port;

        try {
            PacketTracerSessionFactory factory = PacketTracerSessionFactoryImpl.getInstance();
            state = PtmpConnectionState.NEGOTIATING;
            statusDetail = "Negotiating PTMP session parameters";

            PacketTracerSession opened;
            if (hasCredentials(appId, authSecret)) {
                state = PtmpConnectionState.AUTHENTICATING;
                statusDetail = "Authenticating ExApp '" + appId + "'";
                ConnectionNegotiationProperties props = buildProperties(appId, authSecret);
                opened = factory.openSession(host, port, props);
            } else {
                state = PtmpConnectionState.AUTHENTICATING;
                statusDetail = "Authenticating with default PTMP framework credentials";
                opened = factory.openSession(host, port);
            }

            if (opened == null || opened.connection() == null || !opened.isConnected() || !opened.isIpcReady()) {
                String reason = extractReason(opened);
                closeQuietly(opened);
                state = PtmpConnectionState.FAILED;
                statusDetail = "PTMP authentication/negotiation failed: " + reason;
                throw new IOException(statusDetail);
            }

            this.session = opened;
            this.state = PtmpConnectionState.ESTABLISHED;
            this.statusDetail = "Authenticated PTMP session established on " + host + ":" + port;
            return this.session;
        } catch (IOException ex) {
            this.state = PtmpConnectionState.FAILED;
            if (this.statusDetail == null || !this.statusDetail.contains(ex.getMessage())) {
                this.statusDetail = "Connection failed: " + ex.getMessage();
            }
            throw ex;
        } catch (RuntimeException ex) {
            this.state = PtmpConnectionState.FAILED;
            this.statusDetail = "Unexpected PTMP error: " + ex.getMessage();
            throw new IOException(this.statusDetail, ex);
        }
    }

    public synchronized void disconnect() {
        if (session != null) {
            closeQuietly(session);
            session = null;
        }
        state = PtmpConnectionState.NOT_CONNECTED;
        statusDetail = "Disconnected";
    }

    private ConnectionNegotiationProperties buildProperties(String appId, String authSecret) {
        ConnectionNegotiationProperties props = OptionsManager.getInstance().getConnectOpts();
        if (appId != null && !appId.isBlank()) {
            props.setAuthenticationApplication(appId.trim());
        }
        if (authSecret != null && !authSecret.isBlank()) {
            props.setAuthenticationSecret(authSecret);
        }
        return props;
    }

    private static boolean hasCredentials(String appId, String authSecret) {
        return (appId != null && !appId.isBlank()) || (authSecret != null && !authSecret.isBlank());
    }

    private static void validateEndpoint(String host, int port) {
        Objects.requireNonNull(host, "Host must not be null");
        if (host.isBlank()) {
            throw new IllegalArgumentException("Host must not be blank");
        }
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Port must be between 1 and 65535: " + port);
        }
    }

    private static String extractReason(PacketTracerSession opened) {
        if (opened == null) {
            return "null session returned";
        }
        if (opened.connection() != null && opened.connection().getCurrentStatusReason() != null) {
            return opened.connection().getCurrentStatusReason();
        }
        Object status = opened.getSessionStatus();
        return status != null ? status.toString() : "unknown";
    }

    private static void closeQuietly(PacketTracerSession target) {
        if (target == null) {
            return;
        }
        try {
            target.close();
        } catch (IOException ignored) {
            // Best-effort cleanup during failure/disconnect.
        }
    }
}
