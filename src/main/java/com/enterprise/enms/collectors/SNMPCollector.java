package com.enterprise.enms.collectors;

import com.enterprise.enms.models.NetworkMetric;
import org.snmp4j.CommunityTarget;
import org.snmp4j.PDU;
import org.snmp4j.Snmp;
import org.snmp4j.TransportMapping;
import org.snmp4j.event.ResponseEvent;
import org.snmp4j.mp.SnmpConstants;
import org.snmp4j.smi.GenericAddress;
import org.snmp4j.smi.OID;
import org.snmp4j.smi.OctetString;
import org.snmp4j.smi.UdpAddress;
import org.snmp4j.smi.VariableBinding;
import org.snmp4j.transport.DefaultUdpTransportMapping;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Collects MIB-II system identity and uptime metrics from SNMP-enabled devices using SNMP4J.
 */
public class SNMPCollector implements NetworkCollector {

    private static final String OID_SYS_DESCR = "1.3.6.1.2.1.1.1.0";
    private static final String OID_SYS_UPTIME = "1.3.6.1.2.1.1.3.0";
    private static final String OID_SYS_NAME = "1.3.6.1.2.1.1.5.0";

    @Override
    public String getProtocolName() {
        return "SNMP";
    }

    @Override
    public CollectorResult collect(String targetHost, Map<String, String> options) {
        String community = options != null && options.containsKey("community")
                ? options.get("community") : "public";
        int port = options != null && options.containsKey("port")
                ? Integer.parseInt(options.get("port")) : 161;

        try (TransportMapping<UdpAddress> transport = new DefaultUdpTransportMapping();
             Snmp snmp = new Snmp(transport)) {
            transport.listen();

            CommunityTarget<UdpAddress> target = new CommunityTarget<>();
            target.setCommunity(new OctetString(community));
            target.setAddress((UdpAddress) GenericAddress.parse("udp:" + targetHost + "/" + port));
            target.setRetries(1);
            target.setTimeout(1500);
            target.setVersion(SnmpConstants.version2c);

            PDU pdu = new PDU();
            pdu.add(new VariableBinding(new OID(OID_SYS_DESCR)));
            pdu.add(new VariableBinding(new OID(OID_SYS_UPTIME)));
            pdu.add(new VariableBinding(new OID(OID_SYS_NAME)));
            pdu.setType(PDU.GET);

            long startNs = System.nanoTime();
            ResponseEvent<UdpAddress> event = snmp.send(pdu, target);
            double rttMs = (System.nanoTime() - startNs) / 1_000_000.0;

            if (event == null || event.getResponse() == null) {
                return new CollectorResult(false, "SNMP",
                        "No SNMP response from " + targetHost + ":" + port, List.of(), Map.of());
            }

            Map<String, String> attrs = new HashMap<>();
            for (VariableBinding vb : event.getResponse().getVariableBindings()) {
                attrs.put(vb.getOid().toString(), vb.getVariable().toString());
            }
            return new CollectorResult(
                    true,
                    "SNMP",
                    "SNMP response from " + attrs.getOrDefault(OID_SYS_NAME, targetHost),
                    List.of(new NetworkMetric(targetHost, null, "latency_ms", rttMs, "ms", "SNMP")),
                    attrs
            );
        } catch (IOException | RuntimeException ex) {
            return new CollectorResult(false, "SNMP",
                    "SNMP collection failed: " + ex.getMessage(), List.of(), Map.of());
        }
    }
}
