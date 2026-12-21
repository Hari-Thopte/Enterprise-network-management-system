package com.enterprise.enms.collectors;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Thread-safe per-protocol collection metrics (success/failure counts, average duration, timestamps).
 */
public class CollectorMetrics {

    private final Map<String, ProtocolCounter> counters = new ConcurrentHashMap<>();

    public void record(String protocol, boolean success, long durationNanos) {
        String key = protocol != null ? protocol : "UNKNOWN";
        ProtocolCounter counter = counters.computeIfAbsent(key, k -> new ProtocolCounter());
        counter.totalDurationNanos.addAndGet(Math.max(0L, durationNanos));
        Instant now = Instant.now();
        if (success) {
            counter.successCount.incrementAndGet();
            counter.lastSuccessUtc.set(now);
        } else {
            counter.failureCount.incrementAndGet();
            counter.lastFailureUtc.set(now);
        }
    }

    public Snapshot getSnapshot(String protocol) {
        ProtocolCounter c = counters.get(protocol);
        if (c == null) {
            return new Snapshot(protocol, 0, 0, 0.0, null, null);
        }
        long successes = c.successCount.get();
        long failures = c.failureCount.get();
        long total = successes + failures;
        double avgMs = total > 0 ? (c.totalDurationNanos.get() / 1_000_000.0) / total : 0.0;
        return new Snapshot(protocol, successes, failures, avgMs, c.lastSuccessUtc.get(), c.lastFailureUtc.get());
    }

    public Map<String, Snapshot> getAllSnapshots() {
        Map<String, Snapshot> result = new ConcurrentHashMap<>();
        for (String proto : counters.keySet()) {
            result.put(proto, getSnapshot(proto));
        }
        return Map.copyOf(result);
    }

    private static final class ProtocolCounter {
        final AtomicLong successCount = new AtomicLong();
        final AtomicLong failureCount = new AtomicLong();
        final AtomicLong totalDurationNanos = new AtomicLong();
        final AtomicReference<Instant> lastSuccessUtc = new AtomicReference<>();
        final AtomicReference<Instant> lastFailureUtc = new AtomicReference<>();
    }

    public record Snapshot(
            String protocol,
            long successCount,
            long failureCount,
            double averageDurationMs,
            Instant lastSuccessUtc,
            Instant lastFailureUtc
    ) {
    }
}
