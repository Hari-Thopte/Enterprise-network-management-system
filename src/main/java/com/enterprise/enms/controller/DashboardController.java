package com.enterprise.enms.controller;

import com.enterprise.enms.ai.AIDiagnosticService;
import com.enterprise.enms.ai.AnomalyDetectionService;
import com.enterprise.enms.ai.PredictionService;
import com.enterprise.enms.ai.RuleEngine;
import com.enterprise.enms.collectors.HttpServiceCollector;
import com.enterprise.enms.collectors.ICMPCollector;
import com.enterprise.enms.collectors.MulticastDiscoveryCollector;
import com.enterprise.enms.collectors.NetworkCollector;
import com.enterprise.enms.collectors.SNMPCollector;
import com.enterprise.enms.collectors.SSHCollector;
import com.enterprise.enms.collectors.TCPCollector;
import com.enterprise.enms.database.DatabaseConnection;
import com.enterprise.enms.database.DatabaseInitializer;
import com.enterprise.enms.integration.AIServiceClient;
import com.enterprise.enms.integration.PacketTracerAdapter;
import com.enterprise.enms.integration.PacketTracerConnection;
import com.enterprise.enms.integration.PtmpConnectionState;
import com.enterprise.enms.models.DeviceCategory;
import com.enterprise.enms.models.IPAddressRecord;
import com.enterprise.enms.models.Incident;
import com.enterprise.enms.models.NetworkAlert;
import com.enterprise.enms.models.NetworkDevice;
import com.enterprise.enms.models.NetworkGraph;
import com.enterprise.enms.models.VLANRecord;
import com.enterprise.enms.repository.DeviceRepository;
import com.enterprise.enms.security.AuditService;
import com.enterprise.enms.security.AuthorizationService;
import com.enterprise.enms.security.Role;
import com.enterprise.enms.services.DepartmentService;
import com.enterprise.enms.services.FaultDetectionService;
import com.enterprise.enms.services.IPManagementService;
import com.enterprise.enms.services.ISPMonitoringService;
import com.enterprise.enms.services.ImpactAnalysisService;
import com.enterprise.enms.services.IncidentService;
import com.enterprise.enms.services.InventoryImportService;
import com.enterprise.enms.services.MonitoringService;
import com.enterprise.enms.services.ReportService;
import com.enterprise.enms.services.SecurityService;
import com.enterprise.enms.services.VLANService;
import com.enterprise.enms.utils.IPValidator;
import com.enterprise.enms.utils.LocalNetworkInspector;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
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
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Controls the ENMS 2.0 multi-view JavaFX dashboard across all modules.
 */
public class DashboardController {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final String ALL_FILTER = "All";

    // Header badges
    @FXML private Label activeRoleBadge;
    @FXML private Label aiServiceBadge;

    // Sidebar buttons
    @FXML private Button navDashboardBtn;
    @FXML private Button navTopologyBtn;
    @FXML private Button navMonitoringBtn;
    @FXML private Button navDevicesBtn;
    @FXML private Button navIpVlanBtn;
    @FXML private Button navAiBtn;
    @FXML private Button navSecurityBtn;
    @FXML private Button navReportsBtn;
    @FXML private Button navAdminBtn;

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

    // Dashboard & Connection controls
    @FXML private TextField hostField;
    @FXML private TextField portField;
    @FXML private TextField appIdField;
    @FXML private PasswordField secretField;
    @FXML private Label ptmpStateLabel;
    @FXML private Label statusDetailLabel;
    @FXML private Label deviceCountLabel;
    @FXML private Label linkCountLabel;
    @FXML private Label availabilityLabel;
    @FXML private Label openAlertsLabel;
    @FXML private Button connectButton;
    @FXML private Button disconnectButton;
    @FXML private Button fetchTopologyButton;
    @FXML private Button syncDbButton;
    @FXML private Button loadDbButton;
    @FXML private TextArea logArea;

    // Topology view
    @FXML private ScrollPane topologyScrollPane;
    @FXML private Pane topologyCanvas;
    @FXML private Label selectedNodeLabel;
    @FXML private CheckBox coreLabelsOnlyCheck;

    // Monitoring & ISP view
    @FXML private TextField collectorHostField;
    @FXML private ComboBox<String> collectorProtocolBox;
    @FXML private TextField collectorPortField;
    @FXML private Label collectorResultLabel;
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

    // Reports view
    @FXML private TextArea reportArea;

    // Admin & Audit view
    @FXML private ComboBox<String> roleSelectorBox;
    @FXML private TableView<AuditService.AuditEntry> auditTable;
    @FXML private TableColumn<AuditService.AuditEntry, String> colAuditTime;
    @FXML private TableColumn<AuditService.AuditEntry, String> colAuditUser;
    @FXML private TableColumn<AuditService.AuditEntry, String> colAuditRole;
    @FXML private TableColumn<AuditService.AuditEntry, String> colAuditAction;
    @FXML private TableColumn<AuditService.AuditEntry, String> colAuditDetails;

    // Services & Collectors
    private final PacketTracerConnection ptConnection = new PacketTracerConnection();
    private final PacketTracerAdapter ptAdapter = new PacketTracerAdapter(ptConnection);
    private final DatabaseConnection dbConnection = new DatabaseConnection();
    private final DatabaseInitializer dbInitializer = new DatabaseInitializer(dbConnection);
    private final DeviceRepository deviceRepository = new DeviceRepository(dbConnection);
    private final InventoryImportService importService = new InventoryImportService(dbConnection, deviceRepository);
    private final DepartmentService departmentService = new DepartmentService();
    private final IPManagementService ipService = new IPManagementService();
    private final VLANService vlanService = new VLANService();
    private final FaultDetectionService faultService = new FaultDetectionService();
    private final MonitoringService monitoringService = new MonitoringService();
    private final SecurityService securityService = new SecurityService();
    private final ReportService reportService = new ReportService();
    private final ImpactAnalysisService impactService = new ImpactAnalysisService();
    private final IncidentService incidentService = new IncidentService();
    private final ISPMonitoringService ispService = new ISPMonitoringService();
    private final TopologyCanvasView topologyCanvasView = new TopologyCanvasView();

    // Real network collectors
    private final ICMPCollector icmpCollector = new ICMPCollector();
    private final TCPCollector tcpCollector = new TCPCollector();
    private final SNMPCollector snmpCollector = new SNMPCollector();
    private final SSHCollector sshCollector = new SSHCollector();
    private final HttpServiceCollector httpCollector = new HttpServiceCollector();
    private final MulticastDiscoveryCollector multicastCollector = new MulticastDiscoveryCollector();

    // Hybrid AI services
    private final AIServiceClient aiClient = new AIServiceClient();
    private final RuleEngine ruleEngine = new RuleEngine();
    private final AnomalyDetectionService anomalyService = new AnomalyDetectionService(aiClient);
    private final PredictionService predictionService = new PredictionService(aiClient);
    private final AIDiagnosticService aiDiagnosticService = new AIDiagnosticService(aiClient);

    // Security & RBAC
    private final AuthorizationService authService = new AuthorizationService();
    private final AuditService auditService = new AuditService();
    private Role currentRole = Role.ADMINISTRATOR;
    private final String currentUser = "admin";

    // Observable lists
    private final ObservableList<NetworkDevice> masterDevices = FXCollections.observableArrayList();
    private final FilteredList<NetworkDevice> filteredDevices = new FilteredList<>(masterDevices, d -> true);
    private final ObservableList<IPAddressRecord> ipRecords = FXCollections.observableArrayList();
    private final ObservableList<VLANRecord> vlanRecords = FXCollections.observableArrayList();
    private final ObservableList<NetworkAlert> alertRecords = FXCollections.observableArrayList();
    private final ObservableList<SecurityService.SecuritySnapshot> securitySnapshots = FXCollections.observableArrayList();
    private final ObservableList<Incident> incidentRecords = FXCollections.observableArrayList();
    private final ObservableList<ISPMonitoringService.IspHealth> ispRecords = FXCollections.observableArrayList();
    private final ObservableList<AuditService.AuditEntry> auditRecords = FXCollections.observableArrayList();

    private NetworkGraph lastDiscoveredGraph;
    private MonitoringService.MonitoringSnapshot lastMonitoringSnapshot;
    private double topologyZoom = 1.0;
    private boolean topologyFitToScreen = true;
    private String selectedDeviceName;

    @FXML
    public void initialize() {
        hostField.setText(PacketTracerConnection.DEFAULT_HOST);
        portField.setText(String.valueOf(PacketTracerConnection.DEFAULT_PORT));
        appIdField.setText("com.enterprise.enms");
        secretField.setPromptText("Enter ExApp secret");

        collectorHostField.setText("127.0.0.1");
        collectorProtocolBox.getItems().addAll("ICMP", "TCP", "SNMPv2c", "SSH", "HTTP/RESTCONF", "Multicast");
        collectorProtocolBox.setValue("TCP");
        collectorPortField.setText("3306");

        roleSelectorBox.getItems().addAll(
                Role.ADMINISTRATOR.getDisplayName(),
                Role.NETWORK_ENGINEER.getDisplayName(),
                Role.VIEWER.getDisplayName()
        );
        roleSelectorBox.setValue(Role.ADMINISTRATOR.getDisplayName());

        configureDeviceTable();
        configureIpAndVlanTables();
        configureMonitoringAndSecurityTables();
        configureAdminTables();
        configureFilters();

        updateStateUi(PtmpConnectionState.NOT_CONNECTED, "Ready (real collectors + optional PTMP)");
        disconnectButton.setDisable(true);
        fetchTopologyButton.setDisable(true);
        syncDbButton.setDisable(true);
        appendLog("ENMS 2.0 initialized. Java " + System.getProperty("java.version"));
        recordAudit("INIT", "SYSTEM", "ENMS 2.0 desktop session started");
        checkAiServiceHealthAsync();
    }

    private void checkAiServiceHealthAsync() {
        CompletableFuture.supplyAsync(aiClient::isHealthy)
                .thenAccept(up -> Platform.runLater(() ->
                        aiServiceBadge.setText(up ? "AI Engine: Python FastAPI Connected"
                                : "AI Engine: Java Local Fallback")));
    }

    private void configureDeviceTable() {
        ControllerTableSupport.bindDeviceTable(deviceTable, filteredDevices,
                colName, colCategory, colDepartment, colModel, colIp, colPower, colPorts);
    }

    private void configureIpAndVlanTables() {
        ControllerTableSupport.bindIpTable(ipTable, ipRecords,
                colIpDevice, colIpInterface, colIpAddress, colIpMask, colIpAlloc, colIpDup);
        ControllerTableSupport.bindVlanTable(vlanTable, vlanRecords,
                colVlanId, colVlanName, colVlanDevice, colVlanInterface, colVlanMode);
    }

    private void configureMonitoringAndSecurityTables() {
        ControllerTableSupport.bindIspTable(ispTable, ispRecords,
                colIspName, colIspIp, colIspStatus, colIspLatency);
        ControllerTableSupport.bindAlertTable(alertTable, alertRecords,
                colAlertDevice, colAlertType, colAlertSeverity, colAlertStatus, colAlertDesc);
        ControllerTableSupport.bindSecurityTable(securityTable, securitySnapshots,
                colSecDevice, colSecCategory, colSecIp, colSecHash, colSecStatus);
        ControllerTableSupport.bindIncidentTable(incidentTable, incidentRecords,
                colIncTitle, colIncSeverity, colIncStatus);
    }

    private void configureAdminTables() {
        ControllerTableSupport.bindAuditTable(auditTable, auditRecords,
                colAuditTime, colAuditUser, colAuditRole, colAuditAction, colAuditDetails);
    }

    private void configureFilters() {
        categoryFilterBox.getItems().add(ALL_FILTER);
        for (DeviceCategory cat : DeviceCategory.values()) {
            categoryFilterBox.getItems().add(cat.getDisplayName());
        }
        categoryFilterBox.setValue(ALL_FILTER);

        departmentFilterBox.getItems().add(ALL_FILTER);
        departmentFilterBox.getItems().addAll(DepartmentService.STANDARD_DEPARTMENTS);
        departmentFilterBox.setValue(ALL_FILTER);

        deviceSearchField.textProperty().addListener((obs, oldV, newV) -> applyDeviceFilters());
        categoryFilterBox.valueProperty().addListener((obs, oldV, newV) -> applyDeviceFilters());
        departmentFilterBox.valueProperty().addListener((obs, oldV, newV) -> applyDeviceFilters());
    }

    private void applyDeviceFilters() {
        String query = deviceSearchField.getText() != null ? deviceSearchField.getText().trim().toLowerCase() : "";
        String catFilter = categoryFilterBox.getValue();
        String deptFilter = departmentFilterBox.getValue();

        filteredDevices.setPredicate(d -> {
            if (!query.isEmpty()) {
                boolean matchName = d.getName() != null && d.getName().toLowerCase().contains(query);
                boolean matchIp = d.getManagementIp() != null && d.getManagementIp().toLowerCase().contains(query);
                if (!matchName && !matchIp) {
                    return false;
                }
            }
            if (catFilter != null && !ALL_FILTER.equals(catFilter)
                    && !d.getCategory().getDisplayName().equals(catFilter)) {
                return false;
            }
            if (deptFilter != null && !ALL_FILTER.equals(deptFilter)
                    && !d.getDepartmentName().equals(deptFilter)) {
                return false;
            }
            return true;
        });
    }

    // Navigation
    @FXML private void showDashboardView() { switchView(dashboardView, navDashboardBtn); }
    @FXML private void showTopologyView() { switchView(topologyView, navTopologyBtn); onRefreshTopologyCanvas(); }
    @FXML private void showMonitoringView() { switchView(monitoringView, navMonitoringBtn); refreshDepartmentChart(); }
    @FXML private void showDevicesView() { switchView(devicesView, navDevicesBtn); }
    @FXML private void showIpVlanView() { switchView(ipVlanView, navIpVlanBtn); }
    @FXML private void showAiView() { switchView(aiView, navAiBtn); }
    @FXML private void showSecurityView() { switchView(securityView, navSecurityBtn); }
    @FXML private void showReportsView() { switchView(reportsView, navReportsBtn); }
    @FXML private void showAdminView() { switchView(adminView, navAdminBtn); }

    private void switchView(VBox target, Button activeBtn) {
        for (VBox v : List.of(dashboardView, topologyView, monitoringView, devicesView,
                ipVlanView, aiView, securityView, reportsView, adminView)) {
            boolean show = v == target;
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
        String host = hostField.getText().trim();
        Integer port = parsePort();
        if (port == null) {
            return;
        }
        appendLog("Probing TCP " + host + ":" + port + " ...");
        CompletableFuture.supplyAsync(() -> ptAdapter.probeTcp(host, port))
                .thenAccept(reachable -> Platform.runLater(() -> appendLog(
                        reachable
                                ? "TCP port " + port + " is reachable."
                                : "TCP port " + port + " is NOT reachable.")));
    }

    @FXML
    private void onConnectPtmp() {
        if (!authService.canRunCollectorsAndMonitoring(currentRole)) {
            appendLog("Permission denied for role " + currentRole.getDisplayName());
            return;
        }
        String host = hostField.getText().trim();
        Integer port = parsePort();
        if (port == null) {
            return;
        }
        String appId = appIdField.getText();
        String secret = secretField.getText();

        connectButton.setDisable(true);
        updateStateUi(PtmpConnectionState.CONNECTING, "Connecting to " + host + ":" + port + " ...");
        appendLog("Initiating PTMP session to " + host + ":" + port + " ...");

        CompletableFuture.runAsync(() -> {
            try {
                ptAdapter.connect(host, port, appId, secret);
                Platform.runLater(() -> {
                    updateStateUi(ptAdapter.getConnectionState(), ptAdapter.getStatusDetail());
                    disconnectButton.setDisable(false);
                    fetchTopologyButton.setDisable(false);
                    appendLog("PTMP session established and authenticated.");
                    recordAudit("CONNECT_PTMP", "SIMULATOR", "Connected to " + host + ":" + port);
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    updateStateUi(ptAdapter.getConnectionState(), ptAdapter.getStatusDetail());
                    connectButton.setDisable(false);
                    disconnectButton.setDisable(true);
                    fetchTopologyButton.setDisable(true);
                    appendLog("PTMP connection failed: " + ex.getMessage());
                });
            }
        });
    }

    @FXML
    private void onFetchTopology() {
        fetchTopologyButton.setDisable(true);
        appendLog("Discovering full topology (devices, interfaces, wired + wireless links)...");

        CompletableFuture.runAsync(() -> {
            try {
                NetworkGraph graph = ptAdapter.discoverTopology();
                applyLoadedGraph(graph, "Packet Tracer IPC", () -> fetchTopologyButton.setDisable(false));
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    appendLog("Topology discovery failed: " + ex.getMessage());
                    fetchTopologyButton.setDisable(false);
                });
            }
        });
    }

    private void applyLoadedGraph(NetworkGraph graph, String sourceLabel, Runnable onDoneUi) {
        departmentService.classifyDepartments(graph);
        List<IPAddressRecord> ips = ipService.collectIpRecords(graph);
        List<VLANRecord> vlans = vlanService.collectVlanRecords(graph);
        MonitoringService.MonitoringSnapshot mon = monitoringService.evaluateGraph(graph, faultService);
        faultService.inspectTopologyFaults(graph, ips);
        List<SecurityService.SecuritySnapshot> sec = securityService.evaluateSecurityInventory(graph);
        int risk = securityService.calculateRiskScore(graph, faultService.getAlerts(), sec);

        Platform.runLater(() -> {
            lastDiscoveredGraph = graph;
            lastMonitoringSnapshot = mon;

            masterDevices.setAll(graph.getDevices());
            ipRecords.setAll(ips);
            vlanRecords.setAll(vlans);
            alertRecords.setAll(faultService.getAlerts());
            securitySnapshots.setAll(sec);

            deviceCountLabel.setText(String.valueOf(graph.getDeviceCount()));
            linkCountLabel.setText(String.valueOf(graph.getConnectionCount()));
            availabilityLabel.setText(String.format("%.1f%%", mon.availabilityPercent()));
            openAlertsLabel.setText("Alerts: " + faultService.getOpenAlertCount());
            riskScoreLabel.setText("Security Risk Score: " + risk + " / 100");

            syncDbButton.setDisable(false);
            refreshDepartmentChart();
            onRefreshTopologyCanvas();
            appendLog("Loaded from " + sourceLabel + ": " + graph.getDeviceCount()
                    + " devices, " + graph.getConnectionCount() + " connections, "
                    + ips.size() + " IPv4 interfaces.");
            recordAudit("LOAD_TOPOLOGY", sourceLabel,
                    graph.getDeviceCount() + " devices, " + graph.getConnectionCount() + " connections");
            if (onDoneUi != null) {
                onDoneUi.run();
            }
        });
    }

    @FXML
    private void onRefreshTopologyCanvas() {
        boolean coreOnly = coreLabelsOnlyCheck != null && coreLabelsOnlyCheck.isSelected();
        double vpW = topologyScrollPane != null && topologyScrollPane.getWidth() > 0
                ? topologyScrollPane.getWidth() : 780;
        double vpH = topologyScrollPane != null && topologyScrollPane.getHeight() > 0
                ? topologyScrollPane.getHeight() : 460;

        topologyCanvasView.render(topologyCanvas, lastDiscoveredGraph, vpW, vpH, topologyZoom,
                topologyFitToScreen, coreOnly, selectedDeviceName,
                device -> {
                    selectedDeviceName = device.getName();
                    int neighbors = lastDiscoveredGraph != null
                            ? lastDiscoveredGraph.getNeighbors(device.getName()).size()
                            : 0;
                    Set<String> impacted = impactService.computeImpactedDevices(lastDiscoveredGraph, device.getName());
                    selectedNodeLabel.setText("Selected: " + device.getName()
                            + " (" + device.getCategory().getDisplayName() + ", " + device.getModel() + ")"
                            + " | Dept: " + device.getDepartmentName()
                            + " | IP: " + (device.getManagementIp() != null ? device.getManagementIp() : "--")
                            + " | Neighbors: " + neighbors
                            + " | Impact Radius: " + impacted.size() + " reachable nodes");
                    onRefreshTopologyCanvas();
                });
    }

    @FXML private void onZoomInTopology() {
        topologyFitToScreen = false;
        topologyZoom = Math.min(2.5, topologyZoom + 0.25);
        onRefreshTopologyCanvas();
    }

    @FXML private void onZoomOutTopology() {
        topologyFitToScreen = false;
        topologyZoom = Math.max(0.5, topologyZoom - 0.25);
        onRefreshTopologyCanvas();
    }

    @FXML private void onResetZoomTopology() {
        topologyFitToScreen = true;
        topologyZoom = 1.0;
        onRefreshTopologyCanvas();
    }

    @FXML
    private void onRunProtocolCollector() {
        if (!authService.canRunCollectorsAndMonitoring(currentRole)) {
            collectorResultLabel.setText("Permission denied for role " + currentRole.getDisplayName());
            return;
        }
        String host = collectorHostField.getText().trim();
        String proto = collectorProtocolBox.getValue();
        String extra = collectorPortField.getText().trim();
        if ("SNMPv2c".equals(proto) && extra.isEmpty()) {
            collectorResultLabel.setText("Enter an SNMP community string in the Port/Community field.");
            return;
        }
        collectorResultLabel.setText("Running " + proto + " collector against " + host + " ...");

        CompletableFuture.supplyAsync(() -> {
            NetworkCollector collector = switch (proto) {
                case "ICMP" -> icmpCollector;
                case "SNMPv2c" -> snmpCollector;
                case "SSH" -> sshCollector;
                case "HTTP/RESTCONF" -> httpCollector;
                case "Multicast" -> multicastCollector;
                default -> tcpCollector;
            };
            Map<String, String> opts = "SNMPv2c".equals(proto)
                    ? Map.of("community", extra)
                    : Map.of("port", extra.isEmpty()
                    ? ("SSH".equals(proto) ? "22" : ("Multicast".equals(proto) ? "1900" : "80"))
                    : extra);
            return collector.collect(host, opts);
        }).thenAccept(res -> Platform.runLater(() -> {
            collectorResultLabel.setText("[" + res.protocol() + "] " + res.summary());
            appendLog("Collector (" + res.protocol() + " -> " + host + "): " + res.summary());
            recordAudit("RUN_COLLECTOR", proto, host + " -> " + res.reachable());
        }));
    }

    @FXML
    private void onInspectLocalAdapters() {
        try {
            var adapters = LocalNetworkInspector.listLocalAdapters();
            collectorResultLabel.setText("Detected " + adapters.size() + " active local network adapter(s) (see Activity Log).");
            appendLog("Local NetworkInterface adapters (" + adapters.size() + "):");
            for (var a : adapters) {
                appendLog("  - " + a.name() + " (" + a.displayName() + ") MAC=" + a.macAddress()
                        + " IPv4=" + a.ipv4Addresses() + " IPv6=" + a.ipv6Addresses());
            }
            recordAudit("INSPECT_ADAPTERS", "LOCAL_HOST", adapters.size() + " adapters listed");
        } catch (Exception ex) {
            collectorResultLabel.setText("Failed to list local adapters: " + ex.getMessage());
        }
    }

    @FXML
    private void onCheckIspPaths() {
        List<ISPMonitoringService.IspTarget> targets = List.of(
                new ISPMonitoringService.IspTarget("Primary ISP (Localhost)", "127.0.0.1", "Primary"),
                new ISPMonitoringService.IspTarget("Secondary ISP (Cloudflare)", "1.1.1.1", "Secondary")
        );
        CompletableFuture.supplyAsync(() -> ispService.checkIspPaths(targets))
                .thenAccept(results -> Platform.runLater(() -> {
                    ispRecords.setAll(results);
                    appendLog("ISP/WAN health check complete (" + results.size() + " paths checked).");
                }));
    }

    private void refreshDepartmentChart() {
        if (deptBarChart == null || lastDiscoveredGraph == null) {
            return;
        }
        deptBarChart.getData().clear();
        XYChart.Series<String, Number> series = new XYChart.Series<>();
        Map<String, Long> counts = departmentService.countByDepartment(lastDiscoveredGraph);
        for (Map.Entry<String, Long> e : counts.entrySet()) {
            if (e.getValue() > 0) {
                series.getData().add(new XYChart.Data<>(e.getKey(), e.getValue()));
            }
        }
        deptBarChart.getData().add(series);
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
    private void onCreateIncident() {
        if (!authService.canManageIncidentsAndApprovals(currentRole)) {
            appendLog("Permission denied: " + currentRole.getDisplayName() + " cannot create incidents.");
            return;
        }
        String title = faultService.getOpenAlertCount() > 0
                ? "Investigate " + faultService.getOpenAlertCount() + " open network alert(s)"
                : "Scheduled network health inspection";
        Incident inc = incidentService.createIncident(title, NetworkAlert.Severity.HIGH, "netops-engineer");
        incidentRecords.setAll(incidentService.getIncidents());
        recordAudit("CREATE_INCIDENT", "INCIDENT", "#" + inc.getId() + " " + title);
    }

    @FXML
    private void onValidateIp() {
        String candidate = ipValidateField.getText();
        boolean validV4 = IPValidator.isValidIPv4(candidate);
        boolean validV6 = !validV4 && IPValidator.isValidIPv6(candidate);
        if (!validV4 && !validV6) {
            ipValidateResultLabel.setText("Invalid IPv4 / IPv6 address");
            return;
        }
        boolean dup = ipRecords.stream().anyMatch(r -> r.ipAddress().equals(candidate.trim()));
        String kind = validV4 ? "Valid IPv4" : "Valid IPv6";
        ipValidateResultLabel.setText(dup
                ? kind + " (already exists in inventory — duplicate review required)"
                : kind);
    }

    @FXML
    private void onRunMonitoringCheck() {
        if (lastDiscoveredGraph == null) {
            appendLog("Run 'Discover Topology' first before monitoring.");
            return;
        }
        MonitoringService.MonitoringSnapshot mon = monitoringService.evaluateGraph(lastDiscoveredGraph, faultService);
        lastMonitoringSnapshot = mon;
        alertRecords.setAll(faultService.getAlerts());
        var sec = securityService.evaluateSecurityInventory(lastDiscoveredGraph);
        securitySnapshots.setAll(sec);
        int risk = securityService.calculateRiskScore(lastDiscoveredGraph, faultService.getAlerts(), sec);
        riskScoreLabel.setText("Security Risk Score: " + risk + " / 100");
        availabilityLabel.setText(String.format("%.1f%%", mon.availabilityPercent()));
        openAlertsLabel.setText("Alerts: " + faultService.getOpenAlertCount());
        appendLog("Monitoring check finished: " + mon.availableDevices() + "/" + mon.totalDevices()
                + " devices UP (" + String.format("%.1f%%", mon.availabilityPercent()) + ").");
    }

    @FXML
    private void onGenerateReport() {
        String text = reportService.buildSummaryReport(
                lastDiscoveredGraph, departmentService, ipService, lastMonitoringSnapshot, faultService.getAlerts());
        reportArea.setText(text);
        recordAudit("GENERATE_REPORT", "REPORT", "Generated summary report");
    }

    @FXML
    private void onExportCsv() {
        try {
            Path target = Path.of("reports", "enms_inventory.csv");
            reportService.exportDeviceInventoryCsv(target, lastDiscoveredGraph);
            appendLog("Exported inventory CSV to " + target.toAbsolutePath());
            reportArea.appendText(System.lineSeparator() + "CSV exported to: " + target.toAbsolutePath());
            recordAudit("EXPORT_CSV", "REPORT", target.toString());
        } catch (Exception ex) {
            appendLog("CSV export failed: " + ex.getMessage());
        }
    }

    @FXML
    private void onExportPdf() {
        try {
            String text = reportArea.getText().isBlank()
                    ? reportService.buildSummaryReport(
                    lastDiscoveredGraph, departmentService, ipService, lastMonitoringSnapshot, faultService.getAlerts())
                    : reportArea.getText();
            Path target = Path.of("reports", "enms_summary_report.pdf");
            reportService.exportSummaryPdf(target, text);
            appendLog("Exported PDF report to " + target.toAbsolutePath());
            reportArea.appendText(System.lineSeparator() + "PDF exported to: " + target.toAbsolutePath());
            recordAudit("EXPORT_PDF", "REPORT", target.toString());
        } catch (Exception ex) {
            appendLog("PDF export failed: " + ex.getMessage());
        }
    }

    @FXML
    private void onRoleChanged() {
        String selected = roleSelectorBox.getValue();
        for (Role r : Role.values()) {
            if (r.getDisplayName().equals(selected)) {
                currentRole = r;
                break;
            }
        }
        activeRoleBadge.setText("Role: " + currentRole.getDisplayName());
        recordAudit("SWITCH_ROLE", "RBAC", "Active role changed to " + currentRole.getDisplayName());
    }

    @FXML
    private void onSyncDatabase() {
        if (!authService.canModifyDatabaseOrUsers(currentRole)) {
            appendLog("Permission denied: only Administrator can sync database schema.");
            return;
        }
        if (lastDiscoveredGraph == null) {
            appendLog("No discovered topology in memory yet. Click 'Discover Topology' first.");
            return;
        }
        syncDbButton.setDisable(true);
        appendLog("Initializing MySQL schema and importing discovered topology...");

        NetworkGraph graphToSave = lastDiscoveredGraph;
        CompletableFuture.runAsync(() -> {
            try {
                dbInitializer.initializeSchema();
                InventoryImportService.ImportResult res = importService.importTopology(graphToSave);
                Platform.runLater(() -> {
                    appendLog("MySQL sync complete: " + res.devicesSaved() + " devices, "
                            + res.interfacesSaved() + " interfaces, "
                            + res.ipsSaved() + " IPs, "
                            + res.connectionsSaved() + " connections saved.");
                    syncDbButton.setDisable(false);
                    recordAudit("SYNC_MYSQL", "DATABASE", res.devicesSaved() + " devices persisted");
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    appendLog("MySQL sync failed: " + ex.getMessage()
                            + " (check credentials in src/main/resources/config/db.properties)");
                    syncDbButton.setDisable(false);
                });
            }
        });
    }

    @FXML
    private void onLoadFromDatabase() {
        loadDbButton.setDisable(true);
        appendLog("Loading full topology and inventory from MySQL...");

        CompletableFuture.runAsync(() -> {
            try {
                NetworkGraph graph = deviceRepository.loadNetworkGraph();
                applyLoadedGraph(graph, "MySQL", () -> loadDbButton.setDisable(false));
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    appendLog("Database load failed: " + ex.getMessage());
                    loadDbButton.setDisable(false);
                });
            }
        });
    }

    @FXML
    private void onDisconnect() {
        ptAdapter.disconnect();
        updateStateUi(PtmpConnectionState.NOT_CONNECTED, "Disconnected");
        connectButton.setDisable(false);
        disconnectButton.setDisable(true);
        fetchTopologyButton.setDisable(true);
        appendLog("Disconnected from Packet Tracer.");
    }

    public void shutdown() {
        ptAdapter.disconnect();
    }

    private Integer parsePort() {
        try {
            int port = Integer.parseInt(portField.getText().trim());
            if (port < 1 || port > 65535) {
                appendLog("Invalid port number: " + port + " (must be 1-65535)");
                return null;
            }
            return port;
        } catch (NumberFormatException ex) {
            appendLog("Invalid port format: " + portField.getText());
            return null;
        }
    }

    private void updateStateUi(PtmpConnectionState state, String detail) {
        ptmpStateLabel.setText(state.getDisplayName());
        statusDetailLabel.setText(detail != null ? detail : "");
    }

    private void recordAudit(String action, String entity, String details) {
        auditService.record(currentUser, currentRole, action, entity, details);
        auditRecords.setAll(auditService.getEntries());
    }

    private void appendLog(String message) {
        String timestamp = LocalTime.now().format(TIME_FMT);
        logArea.appendText("[" + timestamp + "] " + message + System.lineSeparator());
    }
}
