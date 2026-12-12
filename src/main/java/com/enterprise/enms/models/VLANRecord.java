package com.enterprise.enms.models;

/**
 * Represents a VLAN membership entry observed on a switch port.
 */
public record VLANRecord(
        int vlanId,
        String vlanName,
        String deviceName,
        String interfaceName,
        String membershipType
) {
}
