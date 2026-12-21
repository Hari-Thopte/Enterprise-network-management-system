package com.enterprise.enms.models;

/**
 * Normalized ENMS device categories.
 */
public enum DeviceCategory {
    ROUTER("Router"),
    SWITCH("Switch"),
    MULTILAYER_SWITCH("Multilayer Switch"),
    FIREWALL("Firewall"),
    SERVER("Server"),
    DESKTOP("Desktop"),
    LAPTOP("Laptop"),
    PRINTER("Printer"),
    WIRELESS_AP("Wireless AP"),
    WIRELESS_CONTROLLER("Wireless Controller"),
    IP_PHONE("IP Phone"),
    IOT_DEVICE("IoT Device"),
    CLOUD("Cloud"),
    OTHER("Other");

    private final String displayName;

    DeviceCategory(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
