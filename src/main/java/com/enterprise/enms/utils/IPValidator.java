package com.enterprise.enms.utils;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;

/**
 * Validates IPv4 and IPv6 addresses.
 */
public final class IPValidator {

    private IPValidator() {
    }

    public static boolean isValidIPv6(String ip) {
        if (ip == null || ip.isBlank() || !ip.contains(":")) {
            return false;
        }
        try {
            return InetAddress.getByName(ip.trim()) instanceof Inet6Address;
        } catch (UnknownHostException ex) {
            return false;
        }
    }

    public static boolean isValidIPv4(String ip) {
        if (ip == null || ip.isBlank()) {
            return false;
        }
        String trimmed = ip.trim();
        String[] octets = trimmed.split("\\.", -1);
        if (octets.length != 4) {
            return false;
        }
        for (String octet : octets) {
            if (octet.isEmpty() || octet.length() > 3) {
                return false;
            }
            for (int i = 0; i < octet.length(); i++) {
                if (!Character.isDigit(octet.charAt(i))) {
                    return false;
                }
            }
            int value = Integer.parseInt(octet);
            if (value < 0 || value > 255) {
                return false;
            }
        }
        return true;
    }
}
