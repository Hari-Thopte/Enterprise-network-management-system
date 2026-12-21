package com.enterprise.enms.controller;

import com.enterprise.enms.security.AuthenticationService;
import com.enterprise.enms.security.UserSession;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;

import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Handles user authentication before granting access to the ENMS dashboard.
 */
public class LoginController {

    @FXML private TextField usernameField;
    @FXML private PasswordField passwordField;
    @FXML private Label errorLabel;
    @FXML private Button loginButton;

    private AuthenticationService authService;
    private Consumer<UserSession> onLoginSuccess;

    public void init(AuthenticationService authService, Consumer<UserSession> onLoginSuccess) {
        this.authService = Objects.requireNonNull(authService, "authService must not be null");
        this.onLoginSuccess = Objects.requireNonNull(onLoginSuccess, "onLoginSuccess must not be null");
    }

    @FXML
    private void onLogin() {
        if (authService == null || onLoginSuccess == null) {
            return;
        }
        String username = usernameField.getText();
        char[] password = passwordField.getText() != null ? passwordField.getText().toCharArray() : new char[0];
        try {
            Optional<UserSession> session = authService.authenticate(username, password);
            if (session.isPresent()) {
                errorLabel.setText("");
                passwordField.clear();
                onLoginSuccess.accept(session.get());
            } else {
                errorLabel.setText("Invalid username or password.");
                passwordField.clear();
            }
        } finally {
            Arrays.fill(password, '\0');
        }
    }
}
