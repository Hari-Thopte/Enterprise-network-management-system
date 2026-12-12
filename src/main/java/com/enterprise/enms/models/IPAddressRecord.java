package com.enterprise.enms.models;

/**
 * Represents an IP allocation record associated with a device interface.
 */
public record IPAddressRecord(
        String deviceName,
        String interfaceName,
        String ipAddress,
        String subnetMask,
        String allocationType,
        boolean duplicateInInventory
) {
}
