package com.enterprise.enms.models;

/**
 * Represents a network interface/port discovered on a device.
 */
public class NetworkInterface {

    private final String uuid;
    private final String name;
    private final String interfaceType;
    private String macAddress;
    private String ipAddress;
    private String subnetMask;
    private boolean dhcpEnabled;
    private boolean portUp;
    private boolean protocolUp;
    private boolean powerOn;
    private Integer accessVlan;
    private String remotePortName;

    public NetworkInterface(String uuid, String name, String interfaceType) {
        this.uuid = uuid;
        this.name = name;
        this.interfaceType = interfaceType;
    }

    public String getUuid() {
        return uuid;
    }

    public String getName() {
        return name;
    }

    public String getInterfaceType() {
        return interfaceType;
    }

    public String getMacAddress() {
        return macAddress;
    }

    public void setMacAddress(String macAddress) {
        this.macAddress = macAddress;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public void setIpAddress(String ipAddress) {
        this.ipAddress = ipAddress;
    }

    public String getSubnetMask() {
        return subnetMask;
    }

    public void setSubnetMask(String subnetMask) {
        this.subnetMask = subnetMask;
    }

    public boolean isDhcpEnabled() {
        return dhcpEnabled;
    }

    public void setDhcpEnabled(boolean dhcpEnabled) {
        this.dhcpEnabled = dhcpEnabled;
    }

    public boolean isPortUp() {
        return portUp;
    }

    public void setPortUp(boolean portUp) {
        this.portUp = portUp;
    }

    public boolean isProtocolUp() {
        return protocolUp;
    }

    public void setProtocolUp(boolean protocolUp) {
        this.protocolUp = protocolUp;
    }

    public boolean isPowerOn() {
        return powerOn;
    }

    public void setPowerOn(boolean powerOn) {
        this.powerOn = powerOn;
    }

    public Integer getAccessVlan() {
        return accessVlan;
    }

    public void setAccessVlan(Integer accessVlan) {
        this.accessVlan = accessVlan;
    }

    public String getRemotePortName() {
        return remotePortName;
    }

    public void setRemotePortName(String remotePortName) {
        this.remotePortName = remotePortName;
    }
}
