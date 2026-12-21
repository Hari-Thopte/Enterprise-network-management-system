package com.enterprise.enms.integration;

import java.util.Map;

/**
 * Creates a {@link SimulatorGateway} based on {@code ENMS_PT_ENABLED} and classpath availability
 * of the optional Cisco Packet Tracer IPC framework.
 */
public final class SimulatorGatewayFactory {

    public static final String ENV_PT_ENABLED = "ENMS_PT_ENABLED";

    private SimulatorGatewayFactory() {
    }

    public static SimulatorGateway create() {
        return create(System.getenv());
    }

    static SimulatorGateway create(Map<String, String> env) {
        String flag = env != null ? env.get(ENV_PT_ENABLED) : null;
        if ("false".equalsIgnoreCase(flag != null ? flag.trim() : "")) {
            return new NoOpSimulatorGateway("Packet Tracer disabled via ENMS_PT_ENABLED=false");
        }
        try {
            Class.forName("com.cisco.pt.ptmp.PacketTracerSessionFactory");
            Class<?> connClass = Class.forName("com.enterprise.enms.integration.PacketTracerConnection");
            Class<?> adapterClass = Class.forName("com.enterprise.enms.integration.PacketTracerAdapter");
            Object conn = connClass.getDeclaredConstructor().newInstance();
            Object adapter = adapterClass.getDeclaredConstructor(connClass).newInstance(conn);
            return (SimulatorGateway) adapter;
        } catch (Throwable ex) {
            return new NoOpSimulatorGateway("Packet Tracer IPC JAR not present (running in standalone mode)");
        }
    }
}
