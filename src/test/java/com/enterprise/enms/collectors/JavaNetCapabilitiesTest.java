package com.enterprise.enms.collectors;

import com.enterprise.enms.models.NetworkMetric;
import com.enterprise.enms.utils.IPValidator;
import com.enterprise.enms.utils.LocalNetworkInspector;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class JavaNetCapabilitiesTest {

    @Test
    void udpSyslogReceivesDatagramPacket() throws Exception {
        SyslogCollector syslog = new SyslogCollector();
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<SyslogCollector.ParsedSyslogEvent> received = new AtomicReference<>();

        int port = syslog.startListening(0, ev -> {
            received.set(ev);
            latch.countDown();
        });
        try {
            syslog.sendUdpSyslog("127.0.0.1", port, "%LINK-3-UPDOWN: Interface Gi0/1 failed");
            assertTrue(latch.await(3, TimeUnit.SECONDS));
            assertNotNull(received.get());
            assertEquals("HIGH", received.get().severity());
            assertTrue(received.get().message().contains("Gi0/1"));
        } finally {
            syslog.stopListening();
        }
    }

    @Test
    void tcpTelemetryReceivesMetricOverServerSocket() throws Exception {
        TelemetryCollector telemetry = new TelemetryCollector();
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<NetworkMetric> received = new AtomicReference<>();

        int port = telemetry.startServer(0, m -> {
            received.set(m);
            latch.countDown();
        });
        try {
            telemetry.sendTelemetryLine("127.0.0.1", port, "Router0", "cpu_utilization", 42.5, "%");
            assertTrue(latch.await(3, TimeUnit.SECONDS));
            assertNotNull(received.get());
            assertEquals("Router0", received.get().deviceName());
            assertEquals(42.5, received.get().value(), 0.01);
        } finally {
            telemetry.stopServer();
        }
    }

    @Test
    void localNetworkInspectorAndIPv6ValidatorWork() throws Exception {
        List<LocalNetworkInspector.LocalAdapterInfo> adapters = LocalNetworkInspector.listLocalAdapters();
        assertFalse(adapters.isEmpty());
        assertTrue(IPValidator.isValidIPv6("::1"));
        assertTrue(IPValidator.isValidIPv6("fe80::1"));
        assertFalse(IPValidator.isValidIPv6("not-an-ipv6"));
    }

    @Test
    void httpServiceCollectorHandlesHttpUrlConnectionCookiesAndAuth() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/health", exchange -> {
            exchange.getResponseHeaders().add("Set-Cookie", "enms_session=abc123; Path=/");
            byte[] resp = "{\"status\":\"ok\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, resp.length);
            exchange.getResponseBody().write(resp);
            exchange.close();
        });
        server.start();
        try {
            int port = server.getAddress().getPort();
            HttpServiceCollector http = new HttpServiceCollector();
            NetworkCollector.CollectorResult res = http.collect(
                    "http://127.0.0.1:" + port + "/health",
                    Map.of("username", "admin", "password", "pass"));
            assertTrue(res.reachable());
            assertEquals("200", res.attributes().get("statusCode"));
            assertFalse(http.getCookieManager().getCookieStore().getCookies().isEmpty());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void multicastCollectorJoinsAndLeavesGroupCleanly() {
        MulticastDiscoveryCollector multicast = new MulticastDiscoveryCollector();
        NetworkCollector.CollectorResult res = multicast.collect(
                MulticastDiscoveryCollector.SSDP_GROUP,
                Map.of("port", "0", "timeoutMs", "150"));
        assertTrue(res.reachable());
    }
}
