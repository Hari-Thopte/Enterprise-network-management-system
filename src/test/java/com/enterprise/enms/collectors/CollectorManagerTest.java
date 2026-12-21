package com.enterprise.enms.collectors;

import com.enterprise.enms.models.NetworkMetric;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class CollectorManagerTest {

    @Test
    void registrySupportsPluggableCollectorsAndDefaults() {
        CollectorRegistry registry = CollectorRegistry.createDefault();
        assertTrue(registry.get("icmp").isPresent());
        assertTrue(registry.get("SNMPv2c").isPresent());

        registry.register("MOCK", new NetworkCollector() {
            @Override
            public String getProtocolName() {
                return "MOCK";
            }

            @Override
            public CollectorResult collect(String targetHost, Map<String, String> options) {
                return new CollectorResult(true, "MOCK", "ok", List.of(), Map.of());
            }
        });
        assertTrue(registry.get("mock").isPresent());
    }

    @Test
    void managerEnforcesConcurrencyTimeoutAndTracksMetrics() {
        CollectorRegistry registry = new CollectorRegistry();
        AtomicInteger active = new AtomicInteger(0);
        AtomicInteger peakActive = new AtomicInteger(0);

        registry.register("FAST", new NetworkCollector() {
            @Override
            public String getProtocolName() {
                return "FAST";
            }

            @Override
            public CollectorResult collect(String targetHost, Map<String, String> options) {
                int now = active.incrementAndGet();
                peakActive.accumulateAndGet(now, Math::max);
                try {
                    Thread.sleep(40);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    active.decrementAndGet();
                }
                return new CollectorResult(true, "FAST", "ok",
                        List.of(new NetworkMetric(targetHost, null, "latency_ms", 1.0, "ms", "FAST")), Map.of());
            }
        });

        registry.register("SLOW", new NetworkCollector() {
            @Override
            public String getProtocolName() {
                return "SLOW";
            }

            @Override
            public CollectorResult collect(String targetHost, Map<String, String> options) {
                try {
                    Thread.sleep(2000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return new CollectorResult(true, "SLOW", "late", List.of(), Map.of());
            }
        });

        try (CollectorManager manager = new CollectorManager(registry, new CollectorMetrics(), 4, 4, 2)) {
            List<CollectorManager.CollectionTask> batch = List.of(
                    new CollectorManager.CollectionTask("FAST", "10.0.0.1", Map.of()),
                    new CollectorManager.CollectionTask("FAST", "10.0.0.2", Map.of()),
                    new CollectorManager.CollectionTask("FAST", "10.0.0.3", Map.of()),
                    new CollectorManager.CollectionTask("FAST", "10.0.0.4", Map.of())
            );
            List<NetworkCollector.CollectorResult> results = manager.executeBatch(batch);
            assertEquals(4, results.size());
            assertTrue(results.stream().allMatch(NetworkCollector.CollectorResult::reachable));
            assertTrue(peakActive.get() <= 2, "Per-protocol concurrency must be capped at 2");

            NetworkCollector.CollectorResult timedOut = manager.execute("SLOW", "10.0.0.5", Map.of("timeoutMs", "250"));
            assertFalse(timedOut.reachable());
            assertTrue(timedOut.summary().contains("timed out"));

            CollectorMetrics.Snapshot fastStats = manager.getMetrics().getSnapshot("FAST");
            assertEquals(4, fastStats.successCount());
            assertEquals(0, fastStats.failureCount());
            assertNotNull(fastStats.lastSuccessUtc());

            CollectorMetrics.Snapshot slowStats = manager.getMetrics().getSnapshot("SLOW");
            assertEquals(0, slowStats.successCount());
            assertEquals(1, slowStats.failureCount());
            assertNotNull(slowStats.lastFailureUtc());
        }
    }
}
