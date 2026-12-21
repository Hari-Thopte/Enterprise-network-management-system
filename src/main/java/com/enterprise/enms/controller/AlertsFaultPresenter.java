package com.enterprise.enms.controller;

import com.enterprise.enms.models.IPAddressRecord;
import com.enterprise.enms.models.Incident;
import com.enterprise.enms.models.NetworkAlert;
import com.enterprise.enms.models.NetworkGraph;
import com.enterprise.enms.services.FaultMonitor;
import com.enterprise.enms.services.IncidentService;
import com.enterprise.enms.services.SecurityService;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

import java.util.List;
import java.util.Objects;

/**
 * Presenter managing fault alerts, security snapshots, risk scoring, and incident creation.
 */
final class AlertsFaultPresenter {

    private final FaultMonitor faultService;
    private final SecurityService securityService;
    private final IncidentService incidentService;

    private final ObservableList<NetworkAlert> alertRecords = FXCollections.observableArrayList();
    private final ObservableList<SecurityService.SecuritySnapshot> securitySnapshots = FXCollections.observableArrayList();
    private final ObservableList<Incident> incidentRecords = FXCollections.observableArrayList();

    AlertsFaultPresenter(FaultMonitor faultService, SecurityService securityService, IncidentService incidentService) {
        this.faultService = Objects.requireNonNull(faultService);
        this.securityService = Objects.requireNonNull(securityService);
        this.incidentService = Objects.requireNonNull(incidentService);
    }

    void bindTables(
            TableView<NetworkAlert> alertTable,
            TableColumn<NetworkAlert, String> colAlertDevice,
            TableColumn<NetworkAlert, String> colAlertType,
            TableColumn<NetworkAlert, String> colAlertSeverity,
            TableColumn<NetworkAlert, String> colAlertStatus,
            TableColumn<NetworkAlert, String> colAlertDesc,
            TableView<SecurityService.SecuritySnapshot> securityTable,
            TableColumn<SecurityService.SecuritySnapshot, String> colSecDevice,
            TableColumn<SecurityService.SecuritySnapshot, String> colSecCategory,
            TableColumn<SecurityService.SecuritySnapshot, String> colSecIp,
            TableColumn<SecurityService.SecuritySnapshot, String> colSecHash,
            TableColumn<SecurityService.SecuritySnapshot, String> colSecStatus,
            TableView<Incident> incidentTable,
            TableColumn<Incident, String> colIncTitle,
            TableColumn<Incident, String> colIncSeverity,
            TableColumn<Incident, String> colIncStatus
    ) {
        ControllerTableSupport.bindAlertTable(alertTable, alertRecords,
                colAlertDevice, colAlertType, colAlertSeverity, colAlertStatus, colAlertDesc);
        ControllerTableSupport.bindSecurityTable(securityTable, securitySnapshots,
                colSecDevice, colSecCategory, colSecIp, colSecHash, colSecStatus);
        ControllerTableSupport.bindIncidentTable(incidentTable, incidentRecords,
                colIncTitle, colIncSeverity, colIncStatus);
    }

    void evaluateGraphFaultsAndSecurity(NetworkGraph graph, List<IPAddressRecord> ipRecords,
                                        Label riskScoreLabel, Label openAlertsLabel) {
        faultService.inspectTopologyFaults(graph, ipRecords);
        refreshAlertsAndRisk(graph, riskScoreLabel, openAlertsLabel);
    }

    void refreshAlertsAndRisk(NetworkGraph graph, Label riskScoreLabel, Label openAlertsLabel) {
        alertRecords.setAll(faultService.getAlerts());
        List<SecurityService.SecuritySnapshot> snapshots = securityService.evaluateSecurityInventory(graph);
        securitySnapshots.setAll(snapshots);
        int risk = securityService.calculateRiskScore(graph, faultService.getAlerts(), snapshots);
        riskScoreLabel.setText("Security Risk Score: " + risk + " / 100");
        openAlertsLabel.setText("Alerts: " + faultService.getOpenAlertCount());
    }

    boolean acknowledgeSelected(NetworkAlert selected, Label openAlertsLabel) {
        if (selected == null) {
            return false;
        }
        boolean changed = faultService.acknowledgeAlert(selected);
        if (changed) {
            alertRecords.setAll(faultService.getAlerts());
            openAlertsLabel.setText("Alerts: " + faultService.getOpenAlertCount());
        }
        return changed;
    }

    Incident createIncidentFromOpenAlerts() {
        String title = faultService.getOpenAlertCount() > 0
                ? "Investigate " + faultService.getOpenAlertCount() + " open network alert(s)"
                : "Scheduled network health inspection";
        Incident inc = incidentService.createIncident(title, NetworkAlert.Severity.HIGH, "netops-engineer");
        incidentRecords.setAll(incidentService.getIncidents());
        return inc;
    }
}
