package com.enterprise.enms.controller;

import com.enterprise.enms.models.DeviceCategory;
import com.enterprise.enms.models.NetworkConnection;
import com.enterprise.enms.models.NetworkDevice;
import com.enterprise.enms.models.NetworkGraph;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.StrokeLineCap;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Renders a NetworkGraph G=(V,E) onto a JavaFX canvas with fit-to-screen support,
 * wired &amp; wireless link styling, node spacing, and label collision avoidance.
 */
public class TopologyCanvasView {

    private static final double ZOOM_BASE_WIDTH = 2200.0;
    private static final double ZOOM_BASE_HEIGHT = 1350.0;

    public void render(
            Pane canvas,
            NetworkGraph graph,
            double viewportWidth,
            double viewportHeight,
            double zoom,
            boolean fitToScreen,
            boolean coreLabelsOnly,
            String selectedDeviceName,
            Consumer<NetworkDevice> onDeviceSelected
    ) {
        canvas.getChildren().clear();
        if (graph == null || graph.getDeviceCount() == 0) {
            canvas.setPrefSize(Math.max(viewportWidth, 760), Math.max(viewportHeight, 440));
            Label empty = new Label("No topology discovered yet. Connect to Packet Tracer and click 'Discover Topology'.");
            empty.setStyle("-fx-font-size: 13px; -fx-text-fill: #475569;");
            empty.setLayoutX(28);
            empty.setLayoutY(28);
            canvas.getChildren().add(empty);
            return;
        }

        double width = fitToScreen ? Math.max(viewportWidth - 16, 760) : ZOOM_BASE_WIDTH * zoom;
        double height = fitToScreen ? Math.max(viewportHeight - 16, 460) : ZOOM_BASE_HEIGHT * zoom;
        double padding = fitToScreen ? 44.0 : 100.0;
        double minSpacing = fitToScreen ? 26.0 : 70.0 * Math.max(0.85, zoom);

        canvas.setPrefSize(width, height);
        canvas.setMinSize(width, height);

        double minX = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;

        for (NetworkDevice d : graph.getDevices()) {
            minX = Math.min(minX, d.getXCoordinate());
            maxX = Math.max(maxX, d.getXCoordinate());
            minY = Math.min(minY, d.getYCoordinate());
            maxY = Math.max(maxY, d.getYCoordinate());
        }

        double spanX = Math.max(1.0, maxX - minX);
        double spanY = Math.max(1.0, maxY - minY);
        double usableW = Math.max(200.0, width - 2 * padding);
        double usableH = Math.max(200.0, height - 2 * padding);

        List<NetworkDevice> devices = new ArrayList<>(graph.getDevices());
        Map<String, double[]> coords = new HashMap<>();
        for (NetworkDevice d : devices) {
            double px = padding + ((d.getXCoordinate() - minX) / spanX) * usableW;
            double py = padding + ((d.getYCoordinate() - minY) / spanY) * usableH;
            coords.put(d.getName(), new double[]{px, py});
        }

        relaxOverlappingNodes(devices, coords, width, height, padding, minSpacing);

        // 1. Draw edges (wired solid, wireless dashed blue)
        for (NetworkConnection edge : graph.getConnections()) {
            double[] p1 = coords.get(edge.sourceDeviceName());
            double[] p2 = coords.get(edge.destinationDeviceName());
            if (p1 == null || p2 == null) {
                continue;
            }
            Line line = new Line(p1[0], p1[1], p2[0], p2[1]);
            boolean involvesSelected = selectedDeviceName != null
                    && (selectedDeviceName.equals(edge.sourceDeviceName())
                    || selectedDeviceName.equals(edge.destinationDeviceName()));
            boolean isWireless = "WIRELESS".equalsIgnoreCase(edge.connectionType());

            if (!edge.up()) {
                line.setStroke(Color.web("#ef4444"));
                line.setStrokeWidth(1.8);
                line.getStrokeDashArray().addAll(5.0, 4.0);
            } else if (isWireless) {
                line.setStroke(involvesSelected ? Color.web("#2563eb") : Color.web("#38bdf8"));
                line.setStrokeWidth(involvesSelected ? 2.2 : 1.3);
                line.getStrokeDashArray().addAll(5.0, 4.0);
            } else if (involvesSelected) {
                line.setStroke(Color.web("#2563eb"));
                line.setStrokeWidth(2.4);
            } else {
                line.setStroke(Color.web("#cbd5e1"));
                line.setStrokeWidth(1.5);
            }
            line.setStrokeLineCap(StrokeLineCap.ROUND);
            canvas.getChildren().add(line);
        }

        DropShadow nodeShadow = new DropShadow(5, 0, 1.5, Color.rgb(15, 23, 42, 0.22));
        List<double[]> placedLabelBoxes = new ArrayList<>();

        // 2. Draw vertices
        for (NetworkDevice d : devices) {
            double[] pos = coords.get(d.getName());
            double r = nodeRadius(d.getCategory(), fitToScreen);
            boolean isSelected = d.getName().equals(selectedDeviceName);

            if (isSelected) {
                Circle halo = new Circle(pos[0], pos[1], r + 4.5);
                halo.setFill(Color.TRANSPARENT);
                halo.setStroke(Color.web("#f59e0b"));
                halo.setStrokeWidth(2.6);
                canvas.getChildren().add(halo);
            }

            Circle node = new Circle(pos[0], pos[1], r);
            node.setFill(nodeColor(d));
            node.setStroke(Color.WHITE);
            node.setStrokeWidth(fitToScreen ? 1.5 : 2.0);
            node.setEffect(nodeShadow);
            node.setStyle("-fx-cursor: hand;");
            node.setOnMouseClicked(e -> {
                if (onDeviceSelected != null) {
                    onDeviceSelected.accept(d);
                }
            });

            Tooltip.install(node, new Tooltip(
                    d.getName() + " (" + d.getCategory().getDisplayName() + ")\n"
                            + "Model: " + d.getModel() + "\n"
                            + "IP: " + (d.getManagementIp() != null ? d.getManagementIp() : "--")
                            + " | Dept: " + d.getDepartmentName()
                            + " | Ports: " + d.getInterfaceCount()));

            canvas.getChildren().add(node);
        }

        // 3. Draw labels with collision avoidance
        for (NetworkDevice d : devices) {
            boolean isSelected = d.getName().equals(selectedDeviceName);
            if (coreLabelsOnly && !isCoreOrSelected(d.getCategory(), isSelected)) {
                continue;
            }

            double[] pos = coords.get(d.getName());
            double r = nodeRadius(d.getCategory(), fitToScreen);
            double fontSize = fitToScreen ? 9.0 : 10.0;
            double labelW = Math.max(32.0, d.getName().length() * (fitToScreen ? 5.3 : 6.0) + 8.0);
            double labelH = fitToScreen ? 15.0 : 17.0;

            double[] bestPos = findBestLabelPosition(pos[0], pos[1], r, labelW, labelH,
                    devices, coords, placedLabelBoxes, fitToScreen);
            placedLabelBoxes.add(new double[]{bestPos[0], bestPos[1], labelW, labelH});

            Label label = new Label(d.getName());
            label.setStyle(String.format(
                    "-fx-font-size: %.1fpx; -fx-font-weight: bold; -fx-text-fill: #1e293b; "
                            + "-fx-background-color: rgba(255,255,255,0.90); -fx-background-radius: 3; "
                            + "-fx-border-color: #cbd5e1; -fx-border-radius: 3; -fx-padding: 0 3 0 3;",
                    fontSize));
            label.setLayoutX(bestPos[0]);
            label.setLayoutY(bestPos[1]);
            label.setMouseTransparent(true);
            canvas.getChildren().add(label);
        }
    }

    private static void relaxOverlappingNodes(
            List<NetworkDevice> devices,
            Map<String, double[]> coords,
            double width,
            double height,
            double padding,
            double minDist
    ) {
        int n = devices.size();
        for (int iter = 0; iter < 30; iter++) {
            boolean moved = false;
            for (int i = 0; i < n; i++) {
                double[] p1 = coords.get(devices.get(i).getName());
                for (int j = i + 1; j < n; j++) {
                    double[] p2 = coords.get(devices.get(j).getName());
                    double dx = p2[0] - p1[0];
                    double dy = p2[1] - p1[1];
                    double dist = Math.hypot(dx, dy);
                    if (dist < minDist) {
                        double ux = dist > 0.01 ? dx / dist : 1.0;
                        double uy = dist > 0.01 ? dy / dist : 0.0;
                        double push = (minDist - dist) * 0.35;
                        p1[0] = clamp(p1[0] - ux * push, padding * 0.6, width - padding * 0.6);
                        p1[1] = clamp(p1[1] - uy * push, padding * 0.6, height - padding * 0.6);
                        p2[0] = clamp(p2[0] + ux * push, padding * 0.6, width - padding * 0.6);
                        p2[1] = clamp(p2[1] + uy * push, padding * 0.6, height - padding * 0.6);
                        moved = true;
                    }
                }
            }
            if (!moved) {
                break;
            }
        }
    }

    private static double[] findBestLabelPosition(
            double nx,
            double ny,
            double r,
            double w,
            double h,
            List<NetworkDevice> devices,
            Map<String, double[]> coords,
            List<double[]> placedLabels,
            boolean fitToScreen
    ) {
        double gap = 4.0;
        double[][] candidates = new double[][]{
                {nx - w / 2.0, ny - r - gap - h},      // Above
                {nx - w / 2.0, ny + r + gap},          // Below
                {nx + r + gap, ny - h / 2.0},          // Right
                {nx - r - gap - w, ny - h / 2.0},      // Left
                {nx + r + gap, ny - r - h},            // Top-Right
                {nx - r - gap - w, ny + r + gap}       // Bottom-Left
        };

        double[] best = candidates[0];
        double bestPenalty = Double.MAX_VALUE;

        for (double[] cand : candidates) {
            double lx = cand[0];
            double ly = cand[1];
            double penalty = 0.0;

            for (NetworkDevice other : devices) {
                double[] op = coords.get(other.getName());
                double or = nodeRadius(other.getCategory(), fitToScreen) + 3.0;
                if (rectIntersectsCircle(lx, ly, w, h, op[0], op[1], or)) {
                    penalty += 100.0;
                }
            }
            for (double[] box : placedLabels) {
                if (rectIntersectsRect(lx, ly, w, h, box[0], box[1], box[2], box[3])) {
                    penalty += 50.0;
                }
            }

            if (penalty < bestPenalty) {
                bestPenalty = penalty;
                best = cand;
                if (penalty == 0.0) {
                    break;
                }
            }
        }
        return best;
    }

    private static boolean rectIntersectsCircle(double rx, double ry, double rw, double rh,
                                                double cx, double cy, double cr) {
        double closestX = clamp(cx, rx, rx + rw);
        double closestY = clamp(cy, ry, ry + rh);
        double dx = cx - closestX;
        double dy = cy - closestY;
        return (dx * dx + dy * dy) < (cr * cr);
    }

    private static boolean rectIntersectsRect(double x1, double y1, double w1, double h1,
                                              double x2, double y2, double w2, double h2) {
        return x1 < x2 + w2 && x1 + w1 > x2 && y1 < y2 + h2 && y1 + h1 > y2;
    }

    private static double clamp(double val, double min, double max) {
        return Math.max(min, Math.min(max, val));
    }

    private static boolean isCoreOrSelected(DeviceCategory category, boolean isSelected) {
        if (isSelected) {
            return true;
        }
        return switch (category) {
            case ROUTER, FIREWALL, MULTILAYER_SWITCH, SWITCH, SERVER, WIRELESS_CONTROLLER, WIRELESS_AP, CLOUD -> true;
            default -> false;
        };
    }

    private static double nodeRadius(DeviceCategory category, boolean fitToScreen) {
        double scale = fitToScreen ? 0.72 : 1.0;
        double base = switch (category) {
            case MULTILAYER_SWITCH, ROUTER, FIREWALL -> 12.0;
            case SWITCH, SERVER, WIRELESS_CONTROLLER -> 10.0;
            default -> 8.0;
        };
        return base * scale;
    }

    private static Color nodeColor(NetworkDevice device) {
        if (!device.isPowerOn()) {
            return Color.web("#dc2626");
        }
        return switch (device.getCategory()) {
            case ROUTER -> Color.web("#2563eb");
            case FIREWALL -> Color.web("#ea580c");
            case MULTILAYER_SWITCH, SWITCH -> Color.web("#0d9488");
            case SERVER -> Color.web("#7c3aed");
            case WIRELESS_AP, WIRELESS_CONTROLLER -> Color.web("#0284c7");
            case IOT_DEVICE -> Color.web("#16a34a");
            default -> Color.web("#475569");
        };
    }
}
