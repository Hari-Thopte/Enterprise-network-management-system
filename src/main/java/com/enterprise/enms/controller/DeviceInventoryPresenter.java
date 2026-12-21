package com.enterprise.enms.controller;

import com.enterprise.enms.models.DeviceCategory;
import com.enterprise.enms.models.IPAddressRecord;
import com.enterprise.enms.models.NetworkDevice;
import com.enterprise.enms.models.NetworkGraph;
import com.enterprise.enms.models.VLANRecord;
import com.enterprise.enms.services.IPManagementService;
import com.enterprise.enms.services.VLANService;
import com.enterprise.enms.utils.IPValidator;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

import java.util.List;
import java.util.Objects;

/**
 * Presenter managing device inventory, IP/VLAN tables, filtering, and IP validation.
 */
final class DeviceInventoryPresenter {

    private final IPManagementService ipService;
    private final VLANService vlanService;

    private final ObservableList<NetworkDevice> masterDevices = FXCollections.observableArrayList();
    private final FilteredList<NetworkDevice> filteredDevices = new FilteredList<>(masterDevices, d -> true);
    private final ObservableList<IPAddressRecord> ipRecords = FXCollections.observableArrayList();
    private final ObservableList<VLANRecord> vlanRecords = FXCollections.observableArrayList();

    DeviceInventoryPresenter(IPManagementService ipService, VLANService vlanService) {
        this.ipService = Objects.requireNonNull(ipService);
        this.vlanService = Objects.requireNonNull(vlanService);
    }

    void bindTables(
            TableView<NetworkDevice> deviceTable,
            TableColumn<NetworkDevice, String> colName,
            TableColumn<NetworkDevice, String> colCategory,
            TableColumn<NetworkDevice, String> colDepartment,
            TableColumn<NetworkDevice, String> colModel,
            TableColumn<NetworkDevice, String> colIp,
            TableColumn<NetworkDevice, String> colPower,
            TableColumn<NetworkDevice, Number> colPorts,
            TableView<IPAddressRecord> ipTable,
            TableColumn<IPAddressRecord, String> colIpDevice,
            TableColumn<IPAddressRecord, String> colIpInterface,
            TableColumn<IPAddressRecord, String> colIpAddress,
            TableColumn<IPAddressRecord, String> colIpMask,
            TableColumn<IPAddressRecord, String> colIpAlloc,
            TableColumn<IPAddressRecord, String> colIpDup,
            TableView<VLANRecord> vlanTable,
            TableColumn<VLANRecord, Number> colVlanId,
            TableColumn<VLANRecord, String> colVlanName,
            TableColumn<VLANRecord, String> colVlanDevice,
            TableColumn<VLANRecord, String> colVlanInterface,
            TableColumn<VLANRecord, String> colVlanMode
    ) {
        ControllerTableSupport.bindDeviceTable(deviceTable, filteredDevices,
                colName, colCategory, colDepartment, colModel, colIp, colPower, colPorts);
        ControllerTableSupport.bindIpTable(ipTable, ipRecords,
                colIpDevice, colIpInterface, colIpAddress, colIpMask, colIpAlloc, colIpDup);
        ControllerTableSupport.bindVlanTable(vlanTable, vlanRecords,
                colVlanId, colVlanName, colVlanDevice, colVlanInterface, colVlanMode);
    }

    void configureFilters(
            TextField searchField,
            ComboBox<String> categoryFilterBox,
            ComboBox<String> departmentFilterBox
    ) {
        categoryFilterBox.getItems().add("All Categories");
        for (DeviceCategory c : DeviceCategory.values()) {
            categoryFilterBox.getItems().add(c.getDisplayName());
        }
        categoryFilterBox.setValue("All Categories");

        departmentFilterBox.getItems().addAll(
                "All Departments", "Sales", "Human Resources", "Finance",
                "Public Relations", "IT", "Infrastructure", "Unassigned"
        );
        departmentFilterBox.setValue("All Departments");

        Runnable applyFilter = () -> {
            String query = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase();
            String cat = categoryFilterBox.getValue();
            String dept = departmentFilterBox.getValue();
            filteredDevices.setPredicate(d -> {
                boolean matchName = d.getName() != null && d.getName().toLowerCase().contains(query);
                boolean matchIp = d.getManagementIp() != null && d.getManagementIp().toLowerCase().contains(query);
                boolean matchSearch = query.isEmpty() || matchName || matchIp;
                boolean matchCat = cat == null || "All Categories".equals(cat) || d.getCategory().getDisplayName().equals(cat);
                boolean matchDept = dept == null || "All Departments".equals(dept) || dept.equalsIgnoreCase(d.getDepartmentName());
                return matchSearch && matchCat && matchDept;
            });
        };

        searchField.textProperty().addListener((obs, o, n) -> applyFilter.run());
        categoryFilterBox.setOnAction(e -> applyFilter.run());
        departmentFilterBox.setOnAction(e -> applyFilter.run());
    }

    void updateFromGraph(NetworkGraph graph) {
        if (graph == null) {
            return;
        }
        masterDevices.setAll(graph.getDevices());
        ipRecords.setAll(ipService.collectIpRecords(graph));
        vlanRecords.setAll(vlanService.collectVlanRecords(graph));
    }

    void validateIpInput(TextField ipValidateField, Label resultLabel) {
        String candidate = ipValidateField.getText();
        boolean validV4 = IPValidator.isValidIPv4(candidate);
        boolean validV6 = !validV4 && IPValidator.isValidIPv6(candidate);
        if (!validV4 && !validV6) {
            resultLabel.setText("Invalid IPv4 / IPv6 address");
            return;
        }
        boolean dup = ipRecords.stream().anyMatch(r -> r.ipAddress().equals(candidate.trim()));
        String kind = validV4 ? "Valid IPv4" : "Valid IPv6";
        resultLabel.setText(dup
                ? kind + " (already exists in inventory — duplicate review required)"
                : kind);
    }

    List<IPAddressRecord> getIpRecords() {
        return List.copyOf(ipRecords);
    }
}
