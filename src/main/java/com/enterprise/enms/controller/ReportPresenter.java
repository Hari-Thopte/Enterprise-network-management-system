package com.enterprise.enms.controller;

import com.enterprise.enms.models.NetworkAlert;
import com.enterprise.enms.models.NetworkGraph;
import com.enterprise.enms.services.DepartmentService;
import com.enterprise.enms.services.IPManagementService;
import com.enterprise.enms.services.MonitoringService;
import com.enterprise.enms.services.ReportService;
import javafx.scene.control.TextArea;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Presenter handling summary report generation and CSV/PDF exports.
 */
final class ReportPresenter {

    private final ReportService reportService;
    private final DepartmentService departmentService;
    private final IPManagementService ipService;

    ReportPresenter(ReportService reportService, DepartmentService departmentService, IPManagementService ipService) {
        this.reportService = Objects.requireNonNull(reportService);
        this.departmentService = Objects.requireNonNull(departmentService);
        this.ipService = Objects.requireNonNull(ipService);
    }

    void generateSummary(TextArea reportArea, NetworkGraph graph,
                         MonitoringService.MonitoringSnapshot snapshot,
                         List<NetworkAlert> alerts) {
        String text = reportService.buildSummaryReport(graph, departmentService, ipService, snapshot, alerts);
        reportArea.setText(text);
    }

    void exportCsv(TextArea reportArea, NetworkGraph graph, Consumer<String> logger,
                   SimulatorSyncPresenter.AuditRecorder audit) {
        try {
            Path target = Path.of("reports", "enms_inventory.csv");
            reportService.exportDeviceInventoryCsv(target, graph);
            logger.accept("Exported inventory CSV to " + target.toAbsolutePath());
            reportArea.appendText(System.lineSeparator() + "CSV exported to: " + target.toAbsolutePath());
            audit.record("EXPORT_CSV", "REPORT", target.toString());
        } catch (Exception ex) {
            logger.accept("CSV export failed: " + ex.getMessage());
        }
    }

    void exportPdf(TextArea reportArea, NetworkGraph graph, MonitoringService.MonitoringSnapshot snapshot,
                   List<NetworkAlert> alerts, Consumer<String> logger,
                   SimulatorSyncPresenter.AuditRecorder audit) {
        try {
            String text = reportArea.getText().isBlank()
                    ? reportService.buildSummaryReport(graph, departmentService, ipService, snapshot, alerts)
                    : reportArea.getText();
            Path target = Path.of("reports", "enms_summary_report.pdf");
            reportService.exportSummaryPdf(target, text);
            logger.accept("Exported PDF report to " + target.toAbsolutePath());
            reportArea.appendText(System.lineSeparator() + "PDF exported to: " + target.toAbsolutePath());
            audit.record("EXPORT_PDF", "REPORT", target.toString());
        } catch (Exception ex) {
            logger.accept("PDF export failed: " + ex.getMessage());
        }
    }
}
