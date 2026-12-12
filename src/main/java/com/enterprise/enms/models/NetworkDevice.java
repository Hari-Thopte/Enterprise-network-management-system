package com.enterprise.enms.models;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Represents a discovered enterprise network device.
 */
public class NetworkDevice {

    private final String uuid;
    private final String name;
    private final String model;
    private final String rawType;
    private final DeviceCategory category;
    private boolean powerOn;
    private double xCoordinate;
    private double yCoordinate;
    private String serialNumber;
    private String managementIp;
    private String macAddress;
    private String departmentName = "Unassigned";
    private final List<NetworkInterface> interfaces = new ArrayList<>();

    public NetworkDevice(String uuid, String name, String model, String rawType, DeviceCategory category) {
        this.uuid = uuid;
        this.name = name;
        this.model = model;
        this.rawType = rawType;
        this.category = category;
    }

    public String getUuid() {
        return uuid;
    }

    public String getName() {
        return name;
    }

    public String getModel() {
        return model;
    }

    public String getRawType() {
        return rawType;
    }

    public DeviceCategory getCategory() {
        return category;
    }

    public boolean isPowerOn() {
        return powerOn;
    }

    public void setPowerOn(boolean powerOn) {
        this.powerOn = powerOn;
    }

    public double getXCoordinate() {
        return xCoordinate;
    }

    public void setXCoordinate(double xCoordinate) {
        this.xCoordinate = xCoordinate;
    }

    public double getYCoordinate() {
        return yCoordinate;
    }

    public void setYCoordinate(double yCoordinate) {
        this.yCoordinate = yCoordinate;
    }

    public String getSerialNumber() {
        return serialNumber;
    }

    public void setSerialNumber(String serialNumber) {
        this.serialNumber = serialNumber;
    }

    public String getManagementIp() {
        return managementIp;
    }

    public void setManagementIp(String managementIp) {
        this.managementIp = managementIp;
    }

    public String getMacAddress() {
        return macAddress;
    }

    public void setMacAddress(String macAddress) {
        this.macAddress = macAddress;
    }

    public String getDepartmentName() {
        return departmentName;
    }

    public void setDepartmentName(String departmentName) {
        this.departmentName = departmentName;
    }

    public void addInterface(NetworkInterface networkInterface) {
        interfaces.add(networkInterface);
        if (managementIp == null && networkInterface.getIpAddress() != null && !networkInterface.getIpAddress().isBlank()) {
            managementIp = networkInterface.getIpAddress();
        }
        if (macAddress == null && networkInterface.getMacAddress() != null && !networkInterface.getMacAddress().isBlank()) {
            macAddress = networkInterface.getMacAddress();
        }
    }

    public List<NetworkInterface> getInterfaces() {
        return Collections.unmodifiableList(interfaces);
    }

    public int getInterfaceCount() {
        return interfaces.size();
    }
}
