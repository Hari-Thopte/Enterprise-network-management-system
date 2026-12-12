package com.enterprise.enms;

import com.enterprise.enms.controller.DashboardController;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;
import java.util.Objects;

/**
 * Entry point for the Enterprise Network Management System (ENMS) JavaFX application.
 */
public class MainApp extends Application {

    private DashboardController controller;

    @Override
    public void start(Stage primaryStage) throws IOException {
        FXMLLoader loader = new FXMLLoader(
                Objects.requireNonNull(getClass().getResource("/fxml/dashboard.fxml"), "dashboard.fxml not found"));
        Parent root = loader.load();
        controller = loader.getController();

        Scene scene = new Scene(root, 1140, 740);
        scene.getStylesheets().add(
                Objects.requireNonNull(getClass().getResource("/css/styles.css"), "styles.css not found").toExternalForm());

        primaryStage.setTitle("Enterprise Network Management System (ENMS 2.0)");
        primaryStage.setScene(scene);
        primaryStage.show();
    }

    @Override
    public void stop() {
        if (controller != null) {
            controller.shutdown();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
