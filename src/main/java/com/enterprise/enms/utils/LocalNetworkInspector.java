package com.enterprise.enms.utils;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Inspects local host network adapters using java.net.NetworkInterface, Inet4Address, and Inet6Address.
 */
public final class LocalNetworkInspector {

    private LocalNetworkInspector() {
    }

    public static List<LocalAdapterInfo> listLocalAdapters() throws SocketException {
        List<LocalAdapterInfo> result = new ArrayList<>();
        for (NetworkInterface nif : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!nif.isUp()) {
                continue;
            }
            List<String> ipv4List = new ArrayList<>();
            List<String> ipv6List = new ArrayList<>();
            for (InterfaceAddress ia : nif.getInterfaceAddresses()) {
                InetAddress addr = ia.getAddress();
                if (addr instanceof Inet4Address) {
                    ipv4List.add(addr.getHostAddress() + "/" + ia.getNetworkPrefixLength());
                } else if (addr instanceof Inet6Address) {
                    ipv6List.add(addr.getHostAddress() + "/" + ia.getNetworkPrefixLength());
                }
            }
            if (ipv4List.isEmpty() && ipv6List.isEmpty()) {
                continue;
            }
            String mac = formatMac(nif.getHardwareAddress());
            result.add(new LocalAdapterInfo(
                    nif.getName(),
                    nif.getDisplayName(),
                    nif.isLoopback(),
                    mac,
                    ipv4List,
                    ipv6List
            ));
        }
        return result;
    }

    private static String formatMac(byte[] hw) {
        if (hw == null || hw.length == 0) {
            return "--";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < hw.length; i++) {
            if (i > 0) {
                sb.append(':');
            }
            sb.append(String.format("%02X", hw[i]));
        }
        return sb.toString();
    }

    public record LocalAdapterInfo(
            String name,
            String displayName,
            boolean loopback,
            String macAddress,
            List<String> ipv4Addresses,
            List<String> ipv6Addresses
    ) {
    }
}
