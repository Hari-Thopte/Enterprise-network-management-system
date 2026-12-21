package com.enterprise.enms.collectors;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pluggable registry of {@link NetworkCollector} implementations keyed by protocol name.
 * New protocol collectors can be registered without modifying controller or scheduler code.
 */
public class CollectorRegistry {

    private final Map<String, NetworkCollector> collectors = new ConcurrentHashMap<>();
    private final Map<String, String> displayNames = Collections.synchronizedMap(new LinkedHashMap<>());

    public void register(NetworkCollector collector) {
        Objects.requireNonNull(collector, "collector must not be null");
        register(collector.getProtocolName(), collector);
    }

    public void register(String protocolKey, NetworkCollector collector) {
        if (protocolKey == null || protocolKey.isBlank()) {
            throw new IllegalArgumentException("protocolKey must not be blank");
        }
        Objects.requireNonNull(collector, "collector must not be null");
        String normalized = normalize(protocolKey);
        collectors.put(normalized, collector);
        displayNames.put(normalized, protocolKey.trim());
    }

    public Optional<NetworkCollector> get(String protocolKey) {
        if (protocolKey == null || protocolKey.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(collectors.get(normalize(protocolKey)));
    }

    public Set<String> getRegisteredProtocols() {
        synchronized (displayNames) {
            return Set.copyOf(displayNames.values());
        }
    }

    public static CollectorRegistry createDefault() {
        CollectorRegistry registry = new CollectorRegistry();
        registry.register("ICMP", new ICMPCollector());
        registry.register("TCP", new TCPCollector());
        registry.register("SNMPv2c", new SNMPCollector());
        registry.register("SNMP", new SNMPCollector());
        registry.register("SSH", new SSHCollector());
        registry.register("HTTP/RESTCONF", new HttpServiceCollector());
        registry.register("Multicast", new MulticastDiscoveryCollector());
        return registry;
    }

    private static String normalize(String key) {
        return key.trim().toUpperCase(Locale.ROOT);
    }
}
