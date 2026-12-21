package com.enterprise.enms.controller;

import com.enterprise.enms.database.DatabaseInitializer;
import com.enterprise.enms.integration.PtmpConnectionState;
import com.enterprise.enms.integration.SimulatorGateway;
import com.enterprise.enms.models.NetworkGraph;
import com.enterprise.enms.repository.TopologyRepository;
import com.enterprise.enms.security.CredentialVault;
import com.enterprise.enms.services.InventoryImportService;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Presenter handling optional Packet Tracer IPC lifecycle and MySQL topology persistence.
 */
final class SimulatorSyncPresenter {

    private static final Logger log = LoggerFactory.getLogger(SimulatorSyncPresenter.class);

    private final SimulatorGateway simulatorGateway;
    private final DatabaseInitializer dbInitializer;
    private final TopologyRepository deviceRepository;
    private final InventoryImportService importService;
    private final CredentialVault credentialVault;

    SimulatorSyncPresenter(SimulatorGateway simulatorGateway,
                           DatabaseInitializer dbInitializer,
                           TopologyRepository deviceRepository,
                           InventoryImportService importService,
                           CredentialVault credentialVault) {
        this.simulatorGateway = Objects.requireNonNull(simulatorGateway);
        this.dbInitializer = Objects.requireNonNull(dbInitializer);
        this.deviceRepository = Objects.requireNonNull(deviceRepository);
        this.importService = Objects.requireNonNull(importService);
        this.credentialVault = Objects.requireNonNull(credentialVault);
    }

    void probeTcp(String host, int port, Consumer<String> logger) {
        logger.accept("Probing TCP " + host + ":" + port + " ...");
        CompletableFuture.supplyAsync(() -> simulatorGateway.probeTcp(host, port))
                .thenAccept(reachable -> Platform.runLater(() -> logger.accept(
                        reachable ? "TCP port " + port + " is reachable."
                                : "TCP port " + port + " is NOT reachable.")));
    }

    void connectPtmp(String host, int port, String appId, String rawSecret,
                     Button connectBtn, Button disconnectBtn, Button fetchBtn,
                     Label stateLabel, Label detailLabel,
                     Consumer<String> logger, AuditRecorder audit) {
        String secret = rawSecret;
        if (secret != null && !secret.isBlank()) {
            credentialVault.storeSecret("ptmp.exapp.secret", secret);
            audit.record("CREDENTIAL_STORE", "VAULT", "Updated encrypted PTMP ExApp secret");
        } else {
            secret = credentialVault.retrieveSecret("ptmp.exapp.secret").orElse("");
            if (!secret.isEmpty()) {
                audit.record("CREDENTIAL_ACCESS", "VAULT", "Retrieved PTMP ExApp secret from vault");
            }
        }
        final String resolvedSecret = secret;
        connectBtn.setDisable(true);
        updateState(stateLabel, detailLabel, PtmpConnectionState.CONNECTING, "Connecting to " + host + ":" + port + " ...");

        CompletableFuture.runAsync(() -> {
            try {
                simulatorGateway.connect(host, port, appId, resolvedSecret);
                Platform.runLater(() -> {
                    updateState(stateLabel, detailLabel, simulatorGateway.getConnectionState(), simulatorGateway.getStatusDetail());
                    disconnectBtn.setDisable(false);
                    fetchBtn.setDisable(false);
                    logger.accept("PTMP session established and authenticated.");
                    audit.record("CONNECT_PTMP", "SIMULATOR", "Connected to " + host + ":" + port);
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    updateState(stateLabel, detailLabel, simulatorGateway.getConnectionState(), simulatorGateway.getStatusDetail());
                    connectBtn.setDisable(!simulatorGateway.isAvailable());
                    disconnectBtn.setDisable(true);
                    fetchBtn.setDisable(true);
                    logger.accept("PTMP connection failed: " + ex.getMessage());
                });
            }
        });
    }

    void fetchTopology(Button fetchBtn, BiConsumer<NetworkGraph, Runnable> onGraphLoaded, Consumer<String> logger) {
        fetchBtn.setDisable(true);
        logger.accept("Discovering topology via SimulatorGateway...");
        CompletableFuture.runAsync(() -> {
            try {
                NetworkGraph graph = simulatorGateway.discoverTopology();
                onGraphLoaded.accept(graph, () -> fetchBtn.setDisable(false));
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    logger.accept("Topology discovery failed: " + ex.getMessage());
                    fetchBtn.setDisable(false);
                });
            }
        });
    }

    void syncDatabase(NetworkGraph graph, Button syncBtn, Consumer<String> logger,
                      AuditRecorder audit, Runnable onHealthRefresh) {
        syncBtn.setDisable(true);
        logger.accept("Initializing MySQL schema and importing discovered topology...");
        CompletableFuture.runAsync(() -> {
            try {
                dbInitializer.initializeSchema();
                InventoryImportService.ImportResult res = importService.importTopology(graph);
                Platform.runLater(() -> {
                    logger.accept("MySQL sync complete: " + res.devicesSaved() + " devices saved.");
                    syncBtn.setDisable(false);
                    audit.record("SYNC_MYSQL", "DATABASE", res.devicesSaved() + " devices persisted");
                    onHealthRefresh.run();
                });
            } catch (Exception ex) {
                log.error("MySQL sync failed", ex);
                Platform.runLater(() -> {
                    logger.accept("MySQL sync failed: " + ex.getMessage());
                    syncBtn.setDisable(false);
                });
            }
        });
    }

    void loadFromDatabase(Button loadBtn, BiConsumer<NetworkGraph, Runnable> onGraphLoaded, Consumer<String> logger) {
        loadBtn.setDisable(true);
        logger.accept("Loading full topology and inventory from MySQL...");
        CompletableFuture.runAsync(() -> {
            try {
                NetworkGraph graph = deviceRepository.loadNetworkGraph();
                onGraphLoaded.accept(graph, () -> loadBtn.setDisable(false));
            } catch (Exception ex) {
                log.error("Database load failed", ex);
                Platform.runLater(() -> {
                    logger.accept("Database load failed: " + ex.getMessage());
                    loadBtn.setDisable(false);
                });
            }
        });
    }

    void disconnect(Button connectBtn, Button disconnectBtn, Button fetchBtn,
                    Label stateLabel, Label detailLabel, Consumer<String> logger) {
        simulatorGateway.disconnect();
        updateState(stateLabel, detailLabel, PtmpConnectionState.NOT_CONNECTED, "Disconnected");
        connectBtn.setDisable(!simulatorGateway.isAvailable());
        disconnectBtn.setDisable(true);
        fetchBtn.setDisable(true);
        logger.accept("Disconnected from Packet Tracer.");
    }

    private static void updateState(Label stateLabel, Label detailLabel, PtmpConnectionState state, String detail) {
        stateLabel.setText(state.getDisplayName());
        detailLabel.setText(detail != null ? detail : "");
    }

    @FunctionalInterface
    interface AuditRecorder {
        void record(String action, String entity, String details);
    }
}
