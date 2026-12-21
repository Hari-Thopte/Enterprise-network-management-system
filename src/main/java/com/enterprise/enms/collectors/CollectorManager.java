package com.enterprise.enms.collectors;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Orchestrates pluggable {@link NetworkCollector} execution with a bounded thread pool,
 * global and per-protocol concurrency limits, consistent timeouts, and collection metrics.
 */
public class CollectorManager implements AutoCloseable {

    private static final int DEFAULT_POOL_SIZE = 6;
    private static final int DEFAULT_GLOBAL_CONCURRENCY = 8;
    private static final int DEFAULT_PER_PROTOCOL_CONCURRENCY = 3;
    private static final int MIN_TIMEOUT_MS = 250;
    private static final int MAX_TIMEOUT_MS = 30_000;
    private static final int HARD_TIMEOUT_GRACE_MS = 500;

    private final CollectorRegistry registry;
    private final CollectorMetrics metrics;
    private final ExecutorService executor;
    private final Semaphore globalSemaphore;
    private final int perProtocolConcurrency;
    private final Map<String, Semaphore> protocolSemaphores = new ConcurrentHashMap<>();

    public CollectorManager(CollectorRegistry registry) {
        this(registry, new CollectorMetrics(), DEFAULT_POOL_SIZE, DEFAULT_GLOBAL_CONCURRENCY, DEFAULT_PER_PROTOCOL_CONCURRENCY);
    }

    public CollectorManager(CollectorRegistry registry,
                            CollectorMetrics metrics,
                            int poolSize,
                            int maxGlobalConcurrency,
                            int maxPerProtocolConcurrency) {
        this.registry = Objects.requireNonNull(registry, "registry must not be null");
        this.metrics = Objects.requireNonNull(metrics, "metrics must not be null");
        if (poolSize < 1 || maxGlobalConcurrency < 1 || maxPerProtocolConcurrency < 1) {
            throw new IllegalArgumentException("Pool size and concurrency limits must be >= 1");
        }
        AtomicInteger threadIndex = new AtomicInteger(1);
        this.executor = Executors.newFixedThreadPool(poolSize, r -> {
            Thread t = new Thread(r, "enms-collector-" + threadIndex.getAndIncrement());
            t.setDaemon(true);
            return t;
        });
        this.globalSemaphore = new Semaphore(maxGlobalConcurrency, true);
        this.perProtocolConcurrency = maxPerProtocolConcurrency;
    }

    public CompletableFuture<NetworkCollector.CollectorResult> executeAsync(
            String protocolKey, String targetHost, Map<String, String> options) {
        return CompletableFuture.supplyAsync(() -> execute(protocolKey, targetHost, options));
    }

    public List<NetworkCollector.CollectorResult> executeBatch(List<CollectionTask> tasks) {
        if (tasks == null || tasks.isEmpty()) {
            return List.of();
        }
        List<CompletableFuture<NetworkCollector.CollectorResult>> futures = new ArrayList<>(tasks.size());
        for (CollectionTask task : tasks) {
            futures.add(executeAsync(task.protocolKey(), task.targetHost(), task.options()));
        }
        return futures.stream().map(CompletableFuture::join).toList();
    }

    public NetworkCollector.CollectorResult execute(
            String protocolKey, String targetHost, Map<String, String> options) {
        NetworkCollector collector = registry.get(protocolKey).orElse(null);
        if (collector == null) {
            metrics.record(protocolKey, false, 0L);
            return new NetworkCollector.CollectorResult(
                    false,
                    protocolKey != null ? protocolKey : "UNKNOWN",
                    "Unsupported protocol: " + protocolKey,
                    List.of(),
                    Map.of()
            );
        }

        int timeoutMs = resolveTimeoutMs(options, collector.defaultTimeoutMs());
        Map<String, String> normalizedOptions = new HashMap<>(options != null ? options : Map.of());
        normalizedOptions.put("timeoutMs", String.valueOf(timeoutMs));

        String protoName = collector.getProtocolName();
        Semaphore protoSemaphore = protocolSemaphores.computeIfAbsent(
                protoName.toUpperCase(Locale.ROOT),
                k -> new Semaphore(perProtocolConcurrency, true)
        );

        long startNs = System.nanoTime();
        boolean globalAcquired = false;
        boolean protoAcquired = false;
        try {
            globalAcquired = globalSemaphore.tryAcquire(timeoutMs, TimeUnit.MILLISECONDS);
            if (!globalAcquired) {
                return failResult(protoName, startNs, "Global collector concurrency limit reached (timed out waiting)");
            }
            protoAcquired = protoSemaphore.tryAcquire(timeoutMs, TimeUnit.MILLISECONDS);
            if (!protoAcquired) {
                return failResult(protoName, startNs, "Per-protocol concurrency limit reached for " + protoName);
            }

            Future<NetworkCollector.CollectorResult> taskFuture =
                    executor.submit(() -> collector.collect(targetHost, normalizedOptions));
            try {
                NetworkCollector.CollectorResult result =
                        taskFuture.get((long) timeoutMs + HARD_TIMEOUT_GRACE_MS, TimeUnit.MILLISECONDS);
                long elapsed = System.nanoTime() - startNs;
                metrics.record(protoName, result.reachable(), elapsed);
                return result;
            } catch (TimeoutException ex) {
                taskFuture.cancel(true);
                return failResult(protoName, startNs, protoName + " collection timed out after " + timeoutMs + " ms");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return failResult(protoName, startNs, protoName + " collection interrupted");
        } catch (Exception ex) {
            return failResult(protoName, startNs, protoName + " collection failed: " + ex.getMessage());
        } finally {
            if (protoAcquired) {
                protoSemaphore.release();
            }
            if (globalAcquired) {
                globalSemaphore.release();
            }
        }
    }

    private NetworkCollector.CollectorResult failResult(String protoName, long startNs, String message) {
        metrics.record(protoName, false, System.nanoTime() - startNs);
        return new NetworkCollector.CollectorResult(false, protoName, message, List.of(), Map.of());
    }

    private static int resolveTimeoutMs(Map<String, String> options, int defaultTimeoutMs) {
        if (options != null && options.containsKey("timeoutMs")) {
            try {
                int parsed = Integer.parseInt(options.get("timeoutMs").trim());
                return Math.max(MIN_TIMEOUT_MS, Math.min(MAX_TIMEOUT_MS, parsed));
            } catch (NumberFormatException ignored) {
                // Fall back to collector default.
            }
        }
        return Math.max(MIN_TIMEOUT_MS, Math.min(MAX_TIMEOUT_MS, defaultTimeoutMs));
    }

    public CollectorMetrics getMetrics() {
        return metrics;
    }

    public CollectorRegistry getRegistry() {
        return registry;
    }

    public void shutdown() {
        executor.shutdownNow();
    }

    @Override
    public void close() {
        shutdown();
    }

    public record CollectionTask(String protocolKey, String targetHost, Map<String, String> options) {
    }
}
