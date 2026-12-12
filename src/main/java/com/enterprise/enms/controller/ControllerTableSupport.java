package com.enterprise.enms.controller;

import com.enterprise.enms.models.IPAddressRecord;
import com.enterprise.enms.models.Incident;
import com.enterprise.enms.models.NetworkAlert;
import com.enterprise.enms.models.NetworkDevice;
import com.enterprise.enms.models.VLANRecord;
import com.enterprise.enms.security.AuditService;
import com.enterprise.enms.services.ISPMonitoringService;
import com.enterprise.enms.services.SecurityService;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.ObservableList;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

/**
 * Configures JavaFX TableView cell value factories for ENMS views.
 */
final class ControllerTableSupport {

    private ControllerTableSupport() {
    }

    static void bindDeviceTable(
            TableView<NetworkDevice> table,
            ObservableList<NetworkDevice> items,
            TableColumn<NetworkDevice, String> colName,
            TableColumn<NetworkDevice, String> colCategory,
            TableColumn<NetworkDevice, String> colDepartment,
            TableColumn<NetworkDevice, String> colModel,
            TableColumn<NetworkDevice, String> colIp,
            TableColumn<NetworkDevice, String> colPower,
            TableColumn<NetworkDevice, Number> colPorts
    ) {
        colName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getName()));
        colCategory.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getCategory().getDisplayName()));
        colDepartment.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getDepartmentName()));
        colModel.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getModel()));
        colIp.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getManagementIp() != null ? c.getValue().getManagementIp() : "--"));
        colPower.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().isPowerOn() ? "ON" : "OFF"));
        colPorts.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getInterfaceCount()));
        table.setItems(items);
    }

    static void bindIpTable(
            TableView<IPAddressRecord> table,
            ObservableList<IPAddressRecord> items,
            TableColumn<IPAddressRecord, String> colDevice,
            TableColumn<IPAddressRecord, String> colInterface,
            TableColumn<IPAddressRecord, String> colAddress,
            TableColumn<IPAddressRecord, String> colMask,
            TableColumn<IPAddressRecord, String> colAlloc,
            TableColumn<IPAddressRecord, String> colDup
    ) {
        colDevice.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().deviceName()));
        colInterface.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().interfaceName()));
        colAddress.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().ipAddress()));
        colMask.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().subnetMask()));
        colAlloc.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().allocationType()));
        colDup.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().duplicateInInventory() ? "YES" : "No"));
        table.setItems(items);
    }

    static void bindVlanTable(
            TableView<VLANRecord> table,
            ObservableList<VLANRecord> items,
            TableColumn<VLANRecord, Number> colId,
            TableColumn<VLANRecord, String> colName,
            TableColumn<VLANRecord, String> colDevice,
            TableColumn<VLANRecord, String> colInterface,
            TableColumn<VLANRecord, String> colMode
    ) {
        colId.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().vlanId()));
        colName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().vlanName()));
        colDevice.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().deviceName()));
        colInterface.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().interfaceName()));
        colMode.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().membershipType()));
        table.setItems(items);
    }

    static void bindIspTable(
            TableView<ISPMonitoringService.IspHealth> table,
            ObservableList<ISPMonitoringService.IspHealth> items,
            TableColumn<ISPMonitoringService.IspHealth, String> colName,
            TableColumn<ISPMonitoringService.IspHealth, String> colIp,
            TableColumn<ISPMonitoringService.IspHealth, String> colStatus,
            TableColumn<ISPMonitoringService.IspHealth, String> colLatency
    ) {
        colName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().name()));
        colIp.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().gatewayIp()));
        colStatus.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().status()));
        colLatency.setCellValueFactory(c -> new SimpleStringProperty(
                String.format("%.1f ms", c.getValue().latencyMs())));
        table.setItems(items);
    }

    static void bindAlertTable(
            TableView<NetworkAlert> table,
            ObservableList<NetworkAlert> items,
            TableColumn<NetworkAlert, String> colDevice,
            TableColumn<NetworkAlert, String> colType,
            TableColumn<NetworkAlert, String> colSeverity,
            TableColumn<NetworkAlert, String> colStatus,
            TableColumn<NetworkAlert, String> colDesc
    ) {
        colDevice.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getDeviceName()));
        colType.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getAlertType()));
        colSeverity.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getSeverity().name()));
        colStatus.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getStatus().name()));
        colDesc.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getDescription()));
        table.setItems(items);
    }

    static void bindSecurityTable(
            TableView<SecurityService.SecuritySnapshot> table,
            ObservableList<SecurityService.SecuritySnapshot> items,
            TableColumn<SecurityService.SecuritySnapshot, String> colDevice,
            TableColumn<SecurityService.SecuritySnapshot, String> colCategory,
            TableColumn<SecurityService.SecuritySnapshot, String> colIp,
            TableColumn<SecurityService.SecuritySnapshot, String> colHash,
            TableColumn<SecurityService.SecuritySnapshot, String> colStatus
    ) {
        colDevice.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().deviceName()));
        colCategory.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().category()));
        colIp.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().managementIp()));
        colHash.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().snapshotHashPrefix()));
        colStatus.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().changeStatus()));
        table.setItems(items);
    }

    static void bindIncidentTable(
            TableView<Incident> table,
            ObservableList<Incident> items,
            TableColumn<Incident, String> colTitle,
            TableColumn<Incident, String> colSeverity,
            TableColumn<Incident, String> colStatus
    ) {
        colTitle.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getTitle()));
        colSeverity.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getSeverity().name()));
        colStatus.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getStatus()));
        table.setItems(items);
    }

    static void bindAuditTable(
            TableView<AuditService.AuditEntry> table,
            ObservableList<AuditService.AuditEntry> items,
            TableColumn<AuditService.AuditEntry, String> colTime,
            TableColumn<AuditService.AuditEntry, String> colUser,
            TableColumn<AuditService.AuditEntry, String> colRole,
            TableColumn<AuditService.AuditEntry, String> colAction,
            TableColumn<AuditService.AuditEntry, String> colDetails
    ) {
        colTime.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().timestampUtc().toString()));
        colUser.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().username()));
        colRole.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().role()));
        colAction.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().action()));
        colDetails.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().details()));
        table.setItems(items);
    }
}
