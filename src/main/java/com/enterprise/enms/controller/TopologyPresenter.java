package com.enterprise.enms.controller;

import com.enterprise.enms.models.NetworkGraph;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;

/**
 * Presenter managing interactive topology canvas rendering, zoom, and node selection.
 */
final class TopologyPresenter {

    private final TopologyCanvasView topologyCanvasView = new TopologyCanvasView();
    private double topologyZoom = 1.0;
    private boolean topologyFitToScreen = true;
    private String selectedDeviceName;

    void refreshCanvas(Pane topologyCanvasPane, NetworkGraph graph, Label selectedNodeLabel) {
        double width = topologyCanvasPane.getWidth() > 0 ? topologyCanvasPane.getWidth() : 840;
        double height = topologyCanvasPane.getHeight() > 0 ? topologyCanvasPane.getHeight() : 480;
        topologyCanvasView.render(
                topologyCanvasPane,
                graph,
                width,
                height,
                topologyZoom,
                topologyFitToScreen,
                false,
                selectedDeviceName,
                device -> {
                    selectedDeviceName = device.getName();
                    selectedNodeLabel.setText(device.getName()
                            + " | " + device.getCategory().getDisplayName()
                            + " | Dept: " + device.getDepartmentName()
                            + " | IP: " + (device.getManagementIp() != null ? device.getManagementIp() : "--"));
                    refreshCanvas(topologyCanvasPane, graph, selectedNodeLabel);
                }
        );
    }

    void setFitToScreen(boolean fit, Pane pane, NetworkGraph graph, Label selectedNodeLabel) {
        this.topologyFitToScreen = fit;
        refreshCanvas(pane, graph, selectedNodeLabel);
    }

    void zoomIn(Pane pane, NetworkGraph graph, Label selectedNodeLabel) {
        this.topologyFitToScreen = false;
        this.topologyZoom = Math.min(2.2, topologyZoom + 0.15);
        refreshCanvas(pane, graph, selectedNodeLabel);
    }

    void zoomOut(Pane pane, NetworkGraph graph, Label selectedNodeLabel) {
        this.topologyFitToScreen = false;
        this.topologyZoom = Math.max(0.45, topologyZoom - 0.15);
        refreshCanvas(pane, graph, selectedNodeLabel);
    }

    void resetZoom(Pane pane, NetworkGraph graph, Label selectedNodeLabel) {
        this.topologyFitToScreen = true;
        this.topologyZoom = 1.0;
        refreshCanvas(pane, graph, selectedNodeLabel);
    }
}
