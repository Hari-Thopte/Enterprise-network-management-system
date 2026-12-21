package com.enterprise.enms.controller;

import com.enterprise.enms.ai.AIDiagnosticService;
import com.enterprise.enms.ai.AnomalyDetectionService;
import com.enterprise.enms.ai.PredictionService;
import com.enterprise.enms.ai.RuleEngine;
import com.enterprise.enms.collectors.CollectorManager;
import com.enterprise.enms.collectors.CollectorMetrics;
import com.enterprise.enms.collectors.CollectorRegistry;
import com.enterprise.enms.database.DatabaseConnection;
import com.enterprise.enms.database.DatabaseInitializer;
import com.enterprise.enms.integration.AIServiceClient;
import com.enterprise.enms.integration.PtmpConnectionState;
import com.enterprise.enms.integration.SimulatorGateway;
import com.enterprise.enms.integration.SimulatorGatewayFactory;
import com.enterprise.enms.models.IPAddressRecord;
import com.enterprise.enms.models.Incident;
import com.enterprise.enms.models.NetworkAlert;
import com.enterprise.enms.models.NetworkDevice;
import com.enterprise.enms.models.NetworkGraph;
import com.enterprise.enms.models.VLANRecord;
import com.enterprise.enms.repository.DeviceRepository;
import com.enterprise.enms.security.AuditService;
import com.enterprise.enms.security.AuthenticationService;
import com.enterprise.enms.security.AuthorizationService;
import com.enterprise.enms.security.CredentialVault;
import com.enterprise.enms.security.Role;
import com.enterprise.enms.security.UserSession;
import com.enterprise.enms.services.DepartmentService;
import com.enterprise.enms.services.FaultDetectionService;
import com.enterprise.enms.services.IPManagementService;
import com.enterprise.enms.services.ISPMonitoringService;
import com.enterprise.enms.services.IncidentService;
import com.enterprise.enms.services.InventoryImportService;
import com.enterprise.enms.services.MonitoringService;
import com.enterprise.enms.services.ReportService;
import com.enterprise.enms.services.SecurityService;
import com.enterprise.enms.services.SystemHealthService;
import com.enterprise.enms.services.VLANService;
import com.enterprise.enms.utils.IPValidator;
import com.enterprise.enms.utils.LocalNetworkInspector;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.chart.BarChart;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;

import java.nio.file.Path;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Orchestrates the ENMS 2.0 JavaFX views and delegates domain work to focused presenters.
 */
public class DashboardController {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    // Sidebar nav buttons
    @FXML private Button navDashboardBtn;
    @FXML private Button navTopologyBtn;
    @FXML private Button navMonitoringBtn;
    @FXML private Button navDevicesBtn;
    @FXML private Button navIpVlanBtn;
    @FXML private Button navAiBtn;
    @FXML private Button navSecurityBtn;
    @FXML private Button navReportsBtn;
    @FXML private Button navAdminBtn;

    // Header badges
    @FXML private Label activeRoleBadge;
    @FXML private Label aiServiceBadge;
    @FXML private Label systemHealthLabel;

    // Views
    @FXML private VBox dashboardView;
    @FXML private VBox topologyView;
    @FXML private VBox monitoringView;
    @FXML private VBox devicesView;
    @FXML private VBox ipVlanView;
    @FXML private VBox aiView;
    @FXML private VBox securityView;
    @FXML private VBox reportsView;
    @FXML private VBox adminView;

    // Dashboard controls
    @FXML private TextField hostField;
    @FXML private TextField portField;
    @FXML private TextField appIdField;
    @FXML private PasswordField secretField;
    @FXML private Button probeTcpButton;
    @FXML private Button connectButton;
    @FXML private Button disconnectButton;
    @FXML private Button fetchTopologyButton;
    @FXML private Button syncDbButton;
    @FXML private Button loadDbButton;
    @FXML private Button runCollectorButton;
    @FXML private Button checkIspButton;
    @FXML private Button localAdaptersButton;
    @FXML private Button runMonitoringButton;
    @FXML private Button ackAlertButton;
    @FXML private Button createIncidentButton;
    @FXML private Label ptmpStateLabel;
    @FXML private Label statusDetailLabel;
    @FXML private Label deviceCountLabel;
    @FXML private Label linkCountLabel;
    @FXML private Label availabilityLabel;
    @FXML private Label openAlertsLabel;
    @FXML private TextArea logArea;

    // Collector controls
    @FXML private TextField collectorHostField;
    @FXML private ComboBox<String> collectorProtocolBox;
    @FXML private TextField collectorPortField;
    @FXML private Label collectorResultLabel;

    // Topology view
    @FXML private Pane topologyCanvas;
    @FXML private Label selectedNodeLabel;
    @FXML private CheckBox coreLabelsOnlyCheck;

    // Monitoring & ISP view
    @FXML private BarChart<String, Number> deptBarChart;
    @FXML private TableView<ISPMonitoringService.IspHealth> ispTable;
    @FXML private TableColumn<ISPMonitoringService.IspHealth, String> colIspName;
    @FXML private TableColumn<ISPMonitoringService.IspHealth, String> colIspIp;
    @FXML private TableColumn<ISPMonitoringService.IspHealth, String> colIspStatus;
    @FXML private TableColumn<ISPMonitoringService.IspHealth, String> colIspLatency;

    // Devices & Departments view
    @FXML private TextField deviceSearchField;
    @FXML private ComboBox<String> categoryFilterBox;
    @FXML private ComboBox<String> departmentFilterBox;
    @FXML private TableView<NetworkDevice> deviceTable;
    @FXML private TableColumn<NetworkDevice, String> colName;
    @FXML private TableColumn<NetworkDevice, String> colCategory;
    @FXML private TableColumn<NetworkDevice, String> colDepartment;
    @FXML private TableColumn<NetworkDevice, String> colModel;
    @FXML private TableColumn<NetworkDevice, String> colIp;
    @FXML private TableColumn<NetworkDevice, String> colPower;
    @FXML private TableColumn<NetworkDevice, Number> colPorts;

    // IP & VLAN view
    @FXML private TextField ipValidateField;
    @FXML private Label ipValidateResultLabel;
    @FXML private TableView<IPAddressRecord> ipTable;
    @FXML private TableColumn<IPAddressRecord, String> colIpDevice;
    @FXML private TableColumn<IPAddressRecord, String> colIpInterface;
    @FXML private TableColumn<IPAddressRecord, String> colIpAddress;
    @FXML private TableColumn<IPAddressRecord, String> colIpMask;
    @FXML private TableColumn<IPAddressRecord, String> colIpAlloc;
    @FXML private TableColumn<IPAddressRecord, String> colIpDup;
    @FXML private TableView<VLANRecord> vlanTable;
    @FXML private TableColumn<VLANRecord, Number> colVlanId;
    @FXML private TableColumn<VLANRecord, String> colVlanName;
    @FXML private TableColumn<VLANRecord, String> colVlanDevice;
    @FXML private TableColumn<VLANRecord, String> colVlanInterface;
    @FXML private TableColumn<VLANRecord, String> colVlanMode;

    // AI Assistant view
    @FXML private TextArea aiOutputArea;

    // Security & Incidents view
    @FXML private Label riskScoreLabel;
    @FXML private TableView<NetworkAlert> alertTable;
    @FXML private TableColumn<NetworkAlert, String> colAlertDevice;
    @FXML private TableColumn<NetworkAlert, String> colAlertType;
    @FXML private TableColumn<NetworkAlert, String> colAlertSeverity;
    @FXML private TableColumn<NetworkAlert, String> colAlertStatus;
    @FXML private TableColumn<NetworkAlert, String> colAlertDesc;
    @FXML private TableView<SecurityService.SecuritySnapshot> securityTable;
    @FXML private TableColumn<SecurityService.SecuritySnapshot, String> colSecDevice;
    @FXML private TableColumn<SecurityService.SecuritySnapshot, String> colSecCategory;
    @FXML private TableColumn<SecurityService.SecuritySnapshot, String> colSecIp;
    @FXML private TableColumn<SecurityService.SecuritySnapshot, String> colSecHash;
    @FXML private TableColumn<SecurityService.SecuritySnapshot, String> colSecStatus;
    @FXML private TableView<Incident> incidentTable;
    @FXML private TableColumn<Incident, String> colIncTitle;
    @FXML private TableColumn<Incident, String> colIncSeverity;
    @FXML private TableColumn<Incident, String> colIncStatus;

    // Reports & Admin views
    @FXML private TextArea reportArea;
    @FXML private Label sessionUserLabel;
    @FXML private TableView<AuditService.AuditEntry> auditTable;
    @FXML private TableColumn<AuditService.AuditEntry, String> colAuditTime;
    @FXML private TableColumn<AuditService.AuditEntry, String> colAuditUser;
    @FXML private TableColumn<AuditService.AuditEntry, String> colAuditRole;
    @FXML private TableColumn<AuditService.AuditEntry, String> colAuditAction;
    @FXML private TableColumn<AuditService.AuditEntry, String> colAuditDetails;

    // Core services
    private final SimulatorGateway simulatorGateway = SimulatorGatewayFactory.create();
    private final DatabaseConnection dbConnection = new DatabaseConnection();
    private final DatabaseInitializer dbInitializer = new DatabaseInitializer(dbConnection);
    private final DeviceRepository deviceRepository = new DeviceRepository(dbConnection);
    private final InventoryImportService importService = new InventoryImportService(dbConnection, deviceRepository);
    private final DepartmentService departmentService = new DepartmentService();
    private final IPManagementService ipService = new IPManagementService();
    private final FaultDetectionService faultService = new FaultDetectionService();
    private final ReportService reportService = new ReportService();

    // Collectors & Hybrid AI
    private final CollectorManager collectorManager = new CollectorManager(CollectorRegistry.createDefault());
    private final AIServiceClient aiClient = new AIServiceClient();
    private final RuleEngine ruleEngine = new RuleEngine();
    private final AnomalyDetectionService anomalyService = new AnomalyDetectionService(aiClient);
    private final PredictionService predictionService = new PredictionService(aiClient);
    private final AIDiagnosticService aiDiagnosticService = new AIDiagnosticService(aiClient);
    private final SystemHealthService systemHealthService = new SystemHealthService(
            dbConnection, aiClient, simulatorGateway, collectorManager.getMetrics());

    // Focused Presenters
    private final AuthorizationService authService = new AuthorizationService();
    private final CredentialVault credentialVault = new CredentialVault(
            Path.of("config", "vault.key"), Path.of("config", "vault.store"));
    private final DeviceInventoryPresenter inventoryPresenter = new DeviceInventoryPresenter(ipService, new VLANService());
    private final TopologyPresenter topologyPresenter = new TopologyPresenter();
    private final AlertsFaultPresenter alertsPresenter = new AlertsFaultPresenter(
            faultService, new SecurityService(), new IncidentService());
    private final MonitoringPresenter monitoringPresenter = new MonitoringPresenter(
            collectorManager, new MonitoringService(), new ISPMonitoringService(), departmentService);
    private final SimulatorSyncPresenter simulatorSyncPresenter = new SimulatorSyncPresenter(
            simulatorGateway, dbInitializer, deviceRepository, importService, credentialVault);
    private final ReportPresenter reportPresenter = new ReportPresenter(reportService, departmentService, ipService);

    // Security & Session
    private AuditService auditService = new AuditService(dbConnection);
    private AuthenticationService authenticationService;
    private UserSession currentSession = UserSession.create("guest", Role.VIEWER);
    private Runnable onSignOutCallback;
    private final ObservableList<AuditService.AuditEntry> auditRecords = FXCollections.observableArrayList();

    private NetworkGraph lastDiscoveredGraph;

    @FXML
    public void initialize() {
        hostField.setText("127.0.0.1");
        portField.setText("39000");
        appIdField.setText("com.enterprise.enms");
        secretField.setPromptText("Enter ExApp secret");

        collectorHostField.setText("127.0.0.1");
        collectorProtocolBox.getItems().addAll("ICMP", "TCP", "SNMPv2c", "SSH", "HTTP/RESTCONF", "Multicast");
        collectorProtocolBox.setValue("TCP");
        collectorPortField.setText("3306");

        inventoryPresenter.bindTables(deviceTable, colName, colCategory, colDepartment, colModel, colIp, colPower, colPorts,
                ipTable, colIpDevice, colIpInterface, colIpAddress, colIpMask, colIpAlloc, colIpDup,
                vlanTable, colVlanId, colVlanName, colVlanDevice, colVlanInterface, colVlanMode);
        inventoryPresenter.configureFilters(deviceSearchField, categoryFilterBox, departmentFilterBox);

        monitoringPresenter.bindIspTable(ispTable, colIspName, colIspIp, colIspStatus, colIspLatency);
        alertsPresenter.bindTables(alertTable, colAlertDevice, colAlertType, colAlertSeverity, colAlertStatus, colAlertDesc,
                securityTable, colSecDevice, colSecCategory, colSecIp, colSecHash, colSecStatus,
                incidentTable, colIncTitle, colIncSeverity, colIncStatus);
        ControllerTableSupport.bindAuditTable(auditTable, auditRecords,
                colAuditTime, colAuditUser, colAuditRole, colAuditAction, colAuditDetails);

        updateStateUi(simulatorGateway.getConnectionState(), simulatorGateway.getStatusDetail());
        connectButton.setDisable(!simulatorGateway.isAvailable());
        disconnectButton.setDisable(true);
        fetchTopologyButton.setDisable(true);
        syncDbButton.setDisable(true);

        appendLog("ENMS 2.0 initialized. Java " + System.getProperty("java.version")
                + " | Simulator: " + (simulatorGateway.isAvailable() ? "Packet Tracer Ready" : "Standalone Mode"));
        updateSessionUi();
        onRefreshSystemHealth();
    }

    public void initSession(UserSession session,
                            AuthenticationService authService,
                            AuditService sharedAuditService,
                            Runnable onSignOutCallback) {
        if (session != null) {
            this.currentSession = session;
        }
        this.authenticationService = authService;
        if (sharedAuditService != null) {
            this.auditService = sharedAuditService;
        }
        this.onSignOutCallback = onSignOutCallback;
        updateSessionUi();
        auditRecords.setAll(auditService.getEntries());
    }

    private void updateSessionUi() {
        Role role = currentSession.role();
        boolean canOperate = authService.canRunCollectorsAndMonitoring(role);
        boolean canManageIncidents = authService.canManageIncidentsAndApprovals(role);
        boolean canAckAlerts = authService.canAcknowledgeAlerts(role);
        boolean isAdmin = authService.canModifyDatabaseOrUsers(role);

        activeRoleBadge.setText("User: " + currentSession.username() + " (" + role.getDisplayName() + ")");
        if (sessionUserLabel != null) {
            sessionUserLabel.setText("Signed in as: " + currentSession.username() + " — Role: " + role.getDisplayName()
                    + (isAdmin ? " (Full Admin)" : (canOperate ? " (Operations)" : " (Read-Only)")));
        }

        // Visually enforce RBAC on operational and administrative controls
        if (probeTcpButton != null) probeTcpButton.setDisable(!canOperate);
        if (connectButton != null) connectButton.setDisable(!canOperate || !simulatorGateway.isAvailable());
        if (runCollectorButton != null) runCollectorButton.setDisable(!canOperate);
        if (checkIspButton != null) checkIspButton.setDisable(!canOperate);
        if (localAdaptersButton != null) localAdaptersButton.setDisable(!canOperate);
        if (runMonitoringButton != null) runMonitoringButton.setDisable(!canOperate);
        if (ackAlertButton != null) ackAlertButton.setDisable(!canAckAlerts);
        if (createIncidentButton != null) createIncidentButton.setDisable(!canManageIncidents);
        if (syncDbButton != null) syncDbButton.setDisable(!isAdmin || lastDiscoveredGraph == null);
        if (auditTable != null) {
            auditTable.setVisible(isAdmin);
            auditTable.setManaged(isAdmin);
        }
    }

    @FXML
    private void onRefreshSystemHealth() {
        CompletableFuture.supplyAsync(systemHealthService::checkHealth)
                .thenAccept(health -> Platform.runLater(() -> {
                    aiServiceBadge.setText(health.pythonAiReachable()
                            ? "AI Engine: Python FastAPI Connected"
                            : "AI Engine: Java Local Fallback (Active)");
                    aiServiceBadge.setStyle(health.pythonAiReachable()
                            ? "-fx-text-fill: #86efac; -fx-font-size: 11px; -fx-font-weight: bold;"
                            : "-fx-text-fill: #fbbf24; -fx-font-size: 11px; -fx-font-weight: bold;");
                    if (systemHealthLabel != null) {
                        systemHealthLabel.setText(health.formatSummary());
                    }
                }));
    }

    // Navigation handlers
    @FXML private void showDashboardView() { switchView(dashboardView, navDashboardBtn); }
    @FXML private void showTopologyView() {
        switchView(topologyView, navTopologyBtn);
        topologyPresenter.refreshCanvas(topologyCanvas, lastDiscoveredGraph, selectedNodeLabel);
    }
    @FXML private void showMonitoringView() {
        switchView(monitoringView, navMonitoringBtn);
        monitoringPresenter.refreshDepartmentChart(deptBarChart, lastDiscoveredGraph);
    }
    @FXML private void showDevicesView() { switchView(devicesView, navDevicesBtn); }
    @FXML private void showIpVlanView() { switchView(ipVlanView, navIpVlanBtn); }
    @FXML private void showAiView() { switchView(aiView, navAiBtn); }
    @FXML private void showSecurityView() { switchView(securityView, navSecurityBtn); }
    @FXML private void showReportsView() { switchView(reportsView, navReportsBtn); }
    @FXML private void showAdminView() { switchView(adminView, navAdminBtn); }

    private void switchView(VBox target, Button activeBtn) {
        for (VBox v : List.of(dashboardView, topologyView, monitoringView, devicesView,
                ipVlanView, aiView, securityView, reportsView, adminView)) {
            boolean show = (v == target);
            v.setVisible(show);
            v.setManaged(show);
        }
        for (Button b : List.of(navDashboardBtn, navTopologyBtn, navMonitoringBtn, navDevicesBtn,
                navIpVlanBtn, navAiBtn, navSecurityBtn, navReportsBtn, navAdminBtn)) {
            b.getStyleClass().removeAll("nav-button-active", "nav-button");
            b.getStyleClass().add(b == activeBtn ? "nav-button-active" : "nav-button");
        }
    }

    @FXML
    private void onProbeTcp() {
        if (!requirePermission(authService.canRunCollectorsAndMonitoring(currentSession.role()), "PROBE_TCP", "SIMULATOR")) {
            return;
        }
        String host = hostField.getText().trim();
        Integer port = parsePort();
        if (!isValidHostOrIp(host) || port == null) {
            appendLog("Invalid host or port.");
            return;
        }
        simulatorSyncPresenter.probeTcp(host, port, this::appendLog);
    }

    @FXML
    private void onConnectPtmp() {
        if (!requirePermission(authService.canRunCollectorsAndMonitoring(currentSession.role()), "CONNECT_PTMP", "SIMULATOR")) {
            return;
        }
        String host = hostField.getText().trim();
        Integer port = parsePort();
        String appId = appIdField.getText() != null ? appIdField.getText().trim() : "";
        if (!isValidHostOrIp(host) || port == null || appId.isEmpty()) {
            appendLog("Invalid PTMP host, port, or ExApp ID.");
            return;
        }
        simulatorSyncPresenter.connectPtmp(host, port, appId, secretField.getText(),
                connectButton, disconnectButton, fetchTopologyButton,
                ptmpStateLabel, statusDetailLabel, this::appendLog, this::recordAudit);
    }

    @FXML
    private void onFetchTopology() {
        if (!requirePermission(authService.canRunCollectorsAndMonitoring(currentSession.role()), "FETCH_TOPOLOGY", "SIMULATOR")) {
            return;
        }
        simulatorSyncPresenter.fetchTopology(fetchTopologyButton,
                (graph, onDone) -> applyLoadedGraph(graph, "Packet Tracer", onDone),
                this::appendLog);
    }

    private void applyLoadedGraph(NetworkGraph graph, String sourceName, Runnable onDone) {
        Platform.runLater(() -> {
            lastDiscoveredGraph = graph;
            inventoryPresenter.updateFromGraph(graph);
            deviceCountLabel.setText(String.valueOf(graph.getDeviceCount()));
            linkCountLabel.setText(String.valueOf(graph.getConnectionCount()));

            MonitoringService.MonitoringSnapshot mon = monitoringPresenter.evaluateGraph(graph, faultService);
            availabilityLabel.setText(String.format("%.1f%%", mon.availabilityPercent()));

            alertsPresenter.evaluateGraphFaultsAndSecurity(
                    graph, inventoryPresenter.getIpRecords(), riskScoreLabel, openAlertsLabel);
            topologyPresenter.refreshCanvas(topologyCanvas, graph, selectedNodeLabel);
            monitoringPresenter.refreshDepartmentChart(deptBarChart, graph);
            syncDbButton.setDisable(!authService.canModifyDatabaseOrUsers(currentSession.role()));

            appendLog("Loaded " + sourceName + " topology: " + graph.getDeviceCount()
                    + " devices, " + graph.getConnectionCount() + " connections.");
            recordAudit("LOAD_TOPOLOGY", sourceName.toUpperCase(),
                    graph.getDeviceCount() + " devices, " + graph.getConnectionCount() + " connections");
            if (onDone != null) {
                onDone.run();
            }
        });
    }

    @FXML private void onRefreshTopologyCanvas() {
        topologyPresenter.refreshCanvas(topologyCanvas, lastDiscoveredGraph, selectedNodeLabel);
    }
    @FXML private void onToggleFitToScreen() {
        topologyPresenter.refreshCanvas(topologyCanvas, lastDiscoveredGraph, selectedNodeLabel);
    }
    @FXML private void onZoomInTopology() {
        topologyPresenter.zoomIn(topologyCanvas, lastDiscoveredGraph, selectedNodeLabel);
    }
    @FXML private void onZoomOutTopology() {
        topologyPresenter.zoomOut(topologyCanvas, lastDiscoveredGraph, selectedNodeLabel);
    }
    @FXML private void onResetZoomTopology() {
        topologyPresenter.resetZoom(topologyCanvas, lastDiscoveredGraph, selectedNodeLabel);
    }

    @FXML
    private void onRunProtocolCollector() {
        if (!requirePermission(authService.canRunCollectorsAndMonitoring(currentSession.role()), "RUN_COLLECTOR", "COLLECTOR")) {
            collectorResultLabel.setText("Permission denied for role " + currentSession.role().getDisplayName());
            return;
        }
        String host = collectorHostField.getText().trim();
        if (!isValidHostOrIp(host)) {
            collectorResultLabel.setText("Enter a valid target IP address or hostname.");
            return;
        }
        String proto = collectorProtocolBox.getValue();
        String extra = collectorPortField.getText().trim();
        String snmpKeyId = "snmp.community." + host;
        if ("SNMPv2c".equals(proto)) {
            if (!extra.isEmpty()) {
                credentialVault.storeSecret(snmpKeyId, extra);
                recordAudit("CREDENTIAL_STORE", "VAULT", "Stored encrypted SNMP credential for " + host);
            } else {
                extra = credentialVault.retrieveSecret(snmpKeyId).orElse("");
                if (extra.isEmpty()) {
                    collectorResultLabel.setText("Enter an SNMP community string in the Port/Community field.");
                    return;
                }
                recordAudit("CREDENTIAL_ACCESS", "VAULT", "Retrieved encrypted SNMP credential for " + host);
            }
        }
        collectorResultLabel.setText("Running " + proto + " collector against " + host + " ...");
        Map<String, String> opts = "SNMPv2c".equals(proto)
                ? Map.of("community", extra)
                : Map.of("port", extra.isEmpty()
                ? ("SSH".equals(proto) ? "22" : ("Multicast".equals(proto) ? "1900" : "80"))
                : extra);

        monitoringPresenter.runCollectorAsync(proto, host, opts).thenAccept(res -> Platform.runLater(() -> {
            CollectorMetrics.Snapshot stats = monitoringPresenter.getProtocolMetrics(res.protocol());
            String metricsText = String.format(" [ok=%d, fail=%d, avg=%.1fms]",
                    stats.successCount(), stats.failureCount(), stats.averageDurationMs());
            collectorResultLabel.setText("[" + res.protocol() + "] " + res.summary() + metricsText);
            appendLog("Collector (" + res.protocol() + " -> " + host + "): " + res.summary() + metricsText);
            recordAudit("RUN_COLLECTOR", proto, host + " -> reachable=" + res.reachable());
            onRefreshSystemHealth();
        }));
    }

    @FXML
    private void onInspectLocalAdapters() {
        if (!requirePermission(authService.canRunCollectorsAndMonitoring(currentSession.role()), "INSPECT_ADAPTERS", "LOCAL_HOST")) {
            return;
        }
        try {
            var adapters = LocalNetworkInspector.listLocalAdapters();
            collectorResultLabel.setText("Detected " + adapters.size() + " active local network adapter(s) (see Activity Log).");
            appendLog("Local NetworkInterface adapters (" + adapters.size() + "):");
            for (var a : adapters) {
                appendLog("  - " + a.name() + " (" + a.displayName() + ") MAC=" + a.macAddress());
            }
            recordAudit("INSPECT_ADAPTERS", "LOCAL_HOST", adapters.size() + " adapters listed");
        } catch (Exception ex) {
            collectorResultLabel.setText("Failed to list local adapters: " + ex.getMessage());
        }
    }

    @FXML
    private void onCheckIspPaths() {
        if (!requirePermission(authService.canRunCollectorsAndMonitoring(currentSession.role()), "CHECK_ISP_PATHS", "MONITORING")) {
            return;
        }
        monitoringPresenter.checkDefaultIspPathsAsync()
                .thenAccept(results -> Platform.runLater(() -> {
                    monitoringPresenter.setIspResults(results);
                    appendLog("ISP/WAN health check complete (" + results.size() + " paths checked).");
                }));
    }

    @FXML
    private void onRunAiDiagnosis() {
        aiOutputArea.setText("Running 3-layer Hybrid AI Diagnosis...\n");
        CompletableFuture.supplyAsync(() ->
                aiDiagnosticService.diagnoseCurrentState(lastDiscoveredGraph, faultService.getAlerts()))
                .thenAccept(resp -> Platform.runLater(() -> {
                    aiOutputArea.setText(AiDiagnosticsPresenter.formatDiagnosis(resp));
                    recordAudit("AI_DIAGNOSIS", "AI_ENGINE", resp.engineSource());
                }));
    }

    @FXML
    private void onRunMlSample() {
        List<Double> bandwidthSample = List.of(22.0, 24.5, 21.0, 23.0, 25.0, 22.8, 91.5);
        List<Double> cpuTrendSample = List.of(32.0, 38.0, 44.0, 51.0, 58.0);
        CompletableFuture.runAsync(() -> {
            var anom = anomalyService.analyzeSeries("Multilayer Switch1", "bandwidth_utilization_pct", bandwidthSample);
            var forecast = predictionService.forecast("Router0", "cpu_utilization", cpuTrendSample, 3);
            var ruleAlerts = ruleEngine.evaluateMetrics(List.of(
                    new com.enterprise.enms.models.NetworkMetric(
                            "Multilayer Switch1", "Gi0/1", "bandwidth_utilization_pct", 91.5, "%", "SNMP")
            ));
            Platform.runLater(() -> aiOutputArea.setText(
                    AiDiagnosticsPresenter.formatMlSample(ruleAlerts, anom, forecast)));
        });
    }

    @FXML
    private void onAcknowledgeAlert() {
        if (!requirePermission(authService.canAcknowledgeAlerts(currentSession.role()), "ALERT_ACKNOWLEDGE", "ALERT")) {
            return;
        }
        NetworkAlert selected = alertTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            appendLog("Select an OPEN alert in the table to acknowledge.");
            return;
        }
        if (alertsPresenter.acknowledgeSelected(selected, openAlertsLabel)) {
            recordAudit("ALERT_ACKNOWLEDGE", "ALERT", selected.getDeviceName() + " - " + selected.getAlertType());
            appendLog("Alert acknowledged for " + selected.getDeviceName() + ".");
        } else {
            appendLog("Selected alert is already " + selected.getStatus().name() + ".");
        }
    }

    @FXML
    private void onCreateIncident() {
        if (!requirePermission(authService.canManageIncidentsAndApprovals(currentSession.role()), "CREATE_INCIDENT", "INCIDENT")) {
            return;
        }
        Incident inc = alertsPresenter.createIncidentFromOpenAlerts();
        recordAudit("CREATE_INCIDENT", "INCIDENT", "#" + inc.getId() + " " + inc.getTitle());
    }

    @FXML
    private void onValidateIp() {
        inventoryPresenter.validateIpInput(ipValidateField, ipValidateResultLabel);
    }

    @FXML
    private void onRunMonitoringCheck() {
        if (!requirePermission(authService.canRunCollectorsAndMonitoring(currentSession.role()), "RUN_MONITORING", "MONITORING")) {
            return;
        }
        if (lastDiscoveredGraph == null) {
            appendLog("Run 'Discover Topology' or 'Load from MySQL' first before monitoring.");
            return;
        }
        MonitoringService.MonitoringSnapshot mon = monitoringPresenter.evaluateGraph(lastDiscoveredGraph, faultService);
        alertsPresenter.refreshAlertsAndRisk(lastDiscoveredGraph, riskScoreLabel, openAlertsLabel);
        availabilityLabel.setText(String.format("%.1f%%", mon.availabilityPercent()));
        appendLog("Monitoring check finished: " + mon.availableDevices() + "/" + mon.totalDevices()
                + " devices UP (" + String.format("%.1f%%", mon.availabilityPercent()) + ").");
    }

    @FXML
    private void onGenerateReport() {
        if (!requirePermission(authService.canExportReports(currentSession.role()), "GENERATE_REPORT", "REPORT")) {
            return;
        }
        reportPresenter.generateSummary(reportArea, lastDiscoveredGraph,
                monitoringPresenter.getLastSnapshot(), faultService.getAlerts());
        recordAudit("GENERATE_REPORT", "REPORT", "Generated summary report");
    }

    @FXML
    private void onExportCsv() {
        if (!requirePermission(authService.canExportReports(currentSession.role()), "EXPORT_CSV", "REPORT")) {
            return;
        }
        reportPresenter.exportCsv(reportArea, lastDiscoveredGraph, this::appendLog, this::recordAudit);
    }

    @FXML
    private void onExportPdf() {
        if (!requirePermission(authService.canExportReports(currentSession.role()), "EXPORT_PDF", "REPORT")) {
            return;
        }
        reportPresenter.exportPdf(reportArea, lastDiscoveredGraph,
                monitoringPresenter.getLastSnapshot(), faultService.getAlerts(),
                this::appendLog, this::recordAudit);
    }

    @FXML
    private void onSignOut() {
        if (authenticationService != null) {
            authenticationService.logout(currentSession);
        } else {
            recordAudit("LOGOUT", "AUTH", "User signed out");
        }
        if (onSignOutCallback != null) {
            onSignOutCallback.run();
        }
    }

    @FXML
    private void onSyncDatabase() {
        if (!requirePermission(authService.canModifyDatabaseOrUsers(currentSession.role()), "SYNC_MYSQL", "DATABASE")) {
            return;
        }
        if (lastDiscoveredGraph == null) {
            appendLog("No discovered topology in memory yet.");
            return;
        }
        simulatorSyncPresenter.syncDatabase(lastDiscoveredGraph, syncDbButton,
                this::appendLog, this::recordAudit, this::onRefreshSystemHealth);
    }

    @FXML
    private void onLoadFromDatabase() {
        simulatorSyncPresenter.loadFromDatabase(loadDbButton,
                (graph, onDone) -> applyLoadedGraph(graph, "MySQL", onDone),
                this::appendLog);
    }

    @FXML
    private void onDisconnect() {
        simulatorSyncPresenter.disconnect(connectButton, disconnectButton, fetchTopologyButton,
                ptmpStateLabel, statusDetailLabel, this::appendLog);
    }

    public void shutdown() {
        simulatorGateway.disconnect();
        monitoringPresenter.shutdown();
    }

    private Integer parsePort() {
        try {
            int port = Integer.parseInt(portField.getText().trim());
            return (port >= 1 && port <= 65535) ? port : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private boolean requirePermission(boolean allowed, String action, String entityType) {
        if (!allowed) {
            appendLog("Permission denied (" + action + ") for role " + currentSession.role().getDisplayName());
            recordAudit("PERMISSION_DENIED", entityType, "Denied " + action + " for role " + currentSession.role().getDisplayName());
            return false;
        }
        return true;
    }

    private static boolean isValidHostOrIp(String host) {
        if (host == null || host.isBlank()) {
            return false;
        }
        String trimmed = host.trim();
        return IPValidator.isValidIPv4(trimmed)
                || IPValidator.isValidIPv6(trimmed)
                || trimmed.matches("^[A-Za-z0-9][A-Za-z0-9.-]{0,252}$");
    }

    private void updateStateUi(PtmpConnectionState state, String detail) {
        ptmpStateLabel.setText(state.getDisplayName());
        statusDetailLabel.setText(detail != null ? detail : "");
    }

    private void recordAudit(String action, String entity, String details) {
        auditService.record(currentSession, action, entity, details);
        auditRecords.setAll(auditService.getEntries());
    }

    private void appendLog(String message) {
        String timestamp = LocalTime.now().format(TIME_FMT);
        logArea.appendText("[" + timestamp + "] " + message + System.lineSeparator());
    }
}
