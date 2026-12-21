package com.enterprise.enms.controller;

import com.enterprise.enms.collectors.CollectorManager;
import com.enterprise.enms.collectors.CollectorMetrics;
import com.enterprise.enms.collectors.NetworkCollector;
import com.enterprise.enms.models.NetworkGraph;
import com.enterprise.enms.services.DepartmentService;
import com.enterprise.enms.services.FaultDetectionService;
import com.enterprise.enms.services.ISPMonitoringService;
import com.enterprise.enms.services.MonitoringService;
import com.enterprise.enms.services.NetworkMonitor;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * Presenter managing protocol collector execution, ISP path monitoring,
 * availability evaluation, and department breakdown charts.
 */
final class MonitoringPresenter {

    private final CollectorManager collectorManager;
    private final NetworkMonitor monitoringService;
    private final ISPMonitoringService ispService;
    private final DepartmentService departmentService;

    private final ObservableList<ISPMonitoringService.IspHealth> ispRecords = FXCollections.observableArrayList();
    private MonitoringService.MonitoringSnapshot lastSnapshot;

    MonitoringPresenter(CollectorManager collectorManager,
                        NetworkMonitor monitoringService,
                        ISPMonitoringService ispService,
                        DepartmentService departmentService) {
        this.collectorManager = Objects.requireNonNull(collectorManager);
        this.monitoringService = Objects.requireNonNull(monitoringService);
        this.ispService = Objects.requireNonNull(ispService);
        this.departmentService = Objects.requireNonNull(departmentService);
    }

    void bindIspTable(TableView<ISPMonitoringService.IspHealth> ispTable,
                      TableColumn<ISPMonitoringService.IspHealth, String> colIspName,
                      TableColumn<ISPMonitoringService.IspHealth, String> colIspIp,
                      TableColumn<ISPMonitoringService.IspHealth, String> colIspStatus,
                      TableColumn<ISPMonitoringService.IspHealth, String> colIspLatency) {
        ControllerTableSupport.bindIspTable(ispTable, ispRecords,
                colIspName, colIspIp, colIspStatus, colIspLatency);
    }

    CompletableFuture<NetworkCollector.CollectorResult> runCollectorAsync(
            String protocol, String host, Map<String, String> options) {
        return collectorManager.executeAsync(protocol, host, options);
    }

    CollectorMetrics.Snapshot getProtocolMetrics(String protocol) {
        return collectorManager.getMetrics().getSnapshot(protocol);
    }

    Map<String, CollectorMetrics.Snapshot> getAllCollectorMetrics() {
        return collectorManager.getMetrics().getAllSnapshots();
    }

    CompletableFuture<List<ISPMonitoringService.IspHealth>> checkDefaultIspPathsAsync() {
        List<ISPMonitoringService.IspTarget> targets = List.of(
                new ISPMonitoringService.IspTarget("Primary ISP (Localhost)", "127.0.0.1", "Primary"),
                new ISPMonitoringService.IspTarget("Secondary ISP (Cloudflare)", "1.1.1.1", "Secondary")
        );
        return CompletableFuture.supplyAsync(() -> ispService.checkIspPaths(targets));
    }

    void setIspResults(List<ISPMonitoringService.IspHealth> results) {
        ispRecords.setAll(results);
    }

    MonitoringService.MonitoringSnapshot evaluateGraph(NetworkGraph graph, FaultDetectionService faultService) {
        lastSnapshot = monitoringService.evaluateGraph(graph, faultService);
        return lastSnapshot;
    }

    MonitoringService.MonitoringSnapshot getLastSnapshot() {
        return lastSnapshot;
    }

    void refreshDepartmentChart(BarChart<String, Number> deptBarChart, NetworkGraph graph) {
        if (deptBarChart == null || graph == null) {
            return;
        }
        deptBarChart.getData().clear();
        XYChart.Series<String, Number> series = new XYChart.Series<>();
        Map<String, Long> counts = departmentService.countByDepartment(graph);
        for (Map.Entry<String, Long> e : counts.entrySet()) {
            if (e.getValue() > 0) {
                series.getData().add(new XYChart.Data<>(e.getKey(), e.getValue()));
            }
        }
        deptBarChart.getData().add(series);
    }

    void shutdown() {
        collectorManager.shutdown();
    }
}
