package com.enterprise.enms.models;

import com.cisco.pt.ipc.enums.DeviceType;

/**
 * Normalized ENMS device categories mapped from Packet Tracer device types.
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

    public static DeviceCategory fromPacketTracerType(DeviceType ptType, String model) {
        if (ptType == null) {
            return OTHER;
        }
        return switch (ptType) {
            case ROUTER -> ROUTER;
            case SWITCH -> SWITCH;
            case MULTI_LAYER_SWITCH, SWITCH3650 -> MULTILAYER_SWITCH;
            case ASA, SECURITY_APPLIANCE -> FIREWALL;
            case SERVER, EMBEDDED_SERVER, MERAKI_SERVER, NETWORK_CONTROLLER, CYBER_OBSERVER, DATA_HISTORIAN -> SERVER;
            case PC -> DESKTOP;
            case LAPTOP -> LAPTOP;
            case PRINTER -> PRINTER;
            case ACCESS_POINT, WIRELESS_ROUTER, WIRELESS_ROUTER_NEW_GENERATION,
                 CISCO_ACCESS_POINT, EMBEDDED_CISCO_ACCESS_POINT, LIGHT_WEIGHT_ACCESS_POINT -> WIRELESS_AP;
            case WIRELESS_LAN_CONTROLLER -> WIRELESS_CONTROLLER;
            case IP_PHONE -> IP_PHONE;
            case CLOUD -> CLOUD;
            case IO_E, THING, MCU, SBC, MCUCOMPONENT, HOME_GATEWAY, PDA,
                 TABLET_PC, WIRED_END_DEVICE, WIRELESS_END_DEVICE, PLC -> IOT_DEVICE;
            default -> (model != null && model.toLowerCase().contains("asa")) ? FIREWALL : OTHER;
        };
    }
}
