package com.enterprise.enms.services;

import com.enterprise.enms.models.IPAddressRecord;
import com.enterprise.enms.models.NetworkAlert;
import com.enterprise.enms.models.NetworkDevice;
import com.enterprise.enms.models.NetworkGraph;
import com.enterprise.enms.utils.ExportUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Generates structured administrative reports and exports them to CSV.
 */
public class ReportService {

    public String buildSummaryReport(
            NetworkGraph graph,
            DepartmentService departmentService,
            IPManagementService ipService,
            MonitoringService.MonitoringSnapshot monitoring,
            List<NetworkAlert> alerts
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append("=== ENTERPRISE NETWORK MANAGEMENT SYSTEM REPORT ===").append(System.lineSeparator());
        if (graph == null) {
            sb.append("No topology discovered yet.").append(System.lineSeparator());
            return sb.toString();
        }

        sb.append("Total Devices: ").append(graph.getDeviceCount()).append(System.lineSeparator());
        sb.append("Total Connections: ").append(graph.getConnectionCount()).append(System.lineSeparator());
        if (monitoring != null) {
            sb.append("Available Devices: ").append(monitoring.availableDevices())
                    .append(" / ").append(monitoring.totalDevices())
                    .append(String.format(" (%.1f%%)", monitoring.availabilityPercent()))
                    .append(System.lineSeparator());
        }
        sb.append(System.lineSeparator()).append("--- Department Distribution ---").append(System.lineSeparator());
        Map<String, Long> counts = departmentService.countByDepartment(graph);
        for (Map.Entry<String, Long> entry : counts.entrySet()) {
            sb.append(String.format("  %-20s : %d%n", entry.getKey(), entry.getValue()));
        }

        List<IPAddressRecord> ips = ipService.collectIpRecords(graph);
        long dupCount = ips.stream().filter(IPAddressRecord::duplicateInInventory).count();
        sb.append(System.lineSeparator()).append("--- IP Inventory ---").append(System.lineSeparator());
        sb.append("  Assigned IPv4 Interfaces: ").append(ips.size()).append(System.lineSeparator());
        sb.append("  Duplicate Inventory IPs : ").append(dupCount).append(System.lineSeparator());

        sb.append(System.lineSeparator()).append("--- Active Alerts ---").append(System.lineSeparator());
        if (alerts == null || alerts.isEmpty()) {
            sb.append("  None").append(System.lineSeparator());
        } else {
            for (NetworkAlert alert : alerts) {
                sb.append("  [").append(alert.getSeverity()).append("] ")
                        .append(alert.getDeviceName()).append(" - ")
                        .append(alert.getAlertType()).append(": ")
                        .append(alert.getDescription()).append(System.lineSeparator());
            }
        }
        return sb.toString();
    }

    public void exportDeviceInventoryCsv(Path target, NetworkGraph graph) throws IOException {
        List<String> headers = List.of("Device Name", "Category", "Model", "Department", "Management IP", "MAC", "Power", "Ports");
        List<List<String>> rows = new ArrayList<>();
        if (graph != null) {
            for (NetworkDevice d : graph.getDevices()) {
                rows.add(List.of(
                        d.getName(),
                        d.getCategory().getDisplayName(),
                        d.getModel() != null ? d.getModel() : "",
                        d.getDepartmentName(),
                        d.getManagementIp() != null ? d.getManagementIp() : "",
                        d.getMacAddress() != null ? d.getMacAddress() : "",
                        d.isPowerOn() ? "ON" : "OFF",
                        String.valueOf(d.getInterfaceCount())
                ));
            }
        }
        ExportUtils.writeCsv(target, headers, rows);
    }

    public void exportSummaryPdf(Path target, String reportText) throws IOException {
        if (target.getParent() != null) {
            Files.createDirectories(target.getParent());
        }
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            PDType1Font font = new PDType1Font(Standard14Fonts.FontName.COURIER);

            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(font, 9.5f);
                cs.setLeading(13.0f);
                cs.newLineAtOffset(40, 780);
                int lineCount = 0;
                for (String rawLine : reportText.split("\\R")) {
                    if (lineCount++ >= 54) {
                        break;
                    }
                    String safe = rawLine.replaceAll("[^\\x20-\\x7E]", " ");
                    cs.showText(safe.length() > 95 ? safe.substring(0, 95) : safe);
                    cs.newLine();
                }
                cs.endText();
            }
            doc.save(target.toFile());
        }
    }
}
