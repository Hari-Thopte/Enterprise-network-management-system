package com.enterprise.enms.models;

/**
 * Represents a directed/undirected link edge between two device interfaces.
 */
public record NetworkConnection(
        String uuid,
        String sourceDeviceName,
        String sourceInterfaceName,
        String destinationDeviceName,
        String destinationInterfaceName,
        String connectionType,
        boolean up
) {
}
