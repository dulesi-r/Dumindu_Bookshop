
package lk.dumindu.bookshop.controller;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import lk.dumindu.bookshop.service.AuthService;

public class LoginController {

    @FXML private StackPane root;
    @FXML private ComboBox<String> accountType;
    @FXML private TextField usernameField;
    @FXML private PasswordField passwordField;
    @FXML private CheckBox rememberMe;
    @FXML private Label messageLabel;

    private final AuthService auth = new AuthService();

    @FXML
    public void initialize() {
        accountType.getItems().setAll(
                "Customer Login",
                "Staff Login"
        );
        accountType.getSelectionModel().selectFirst();
    }

    @FXML
    private void handleLogin() {
        try {
            String selected = accountType.getValue();

            if (selected == null) {
                throw new IllegalArgumentException(
                        "Choose Customer or Staff login."
                );
            }

            if (usernameField.getText() == null
                    || usernameField.getText().isBlank()
                    || passwordField.getText() == null
                    || passwordField.getText().isBlank()) {

                throw new IllegalArgumentException(
                        "Enter your username/email and password."
                );
            }

            if (selected.startsWith("Customer")) {
                auth.loginCustomer(
                        usernameField.getText().trim(),
                        passwordField.getText()
                );
            } else {
                auth.loginStaff(
                        usernameField.getText().trim(),
                        passwordField.getText()
                );
            }

            open(
                    selected.startsWith("Customer")
                            ? "/fxml/customer-portal.fxml"
                            : "/fxml/staff-dashboard.fxml",
                    selected
            );

        } catch (Exception ex) {
            ex.printStackTrace();

            messageLabel.setText(
                    ex.getMessage() == null
                            ? "Unable to sign in."
                            : ex.getMessage()
            );
        }
    }

    @FXML
    private void backToHome() {
        try {
            open("/fxml/welcome.fxml", "Dumindu Bookshop");
        } catch (Exception ex) {
            ex.printStackTrace();
            messageLabel.setText(ex.getMessage());
        }
    }

    @FXML
    private void openRegister() {
        try {
            open("/fxml/register.fxml", "Create New Account");
        } catch (Exception ex) {
            ex.printStackTrace();

            messageLabel.setText(
                    ex.getMessage() == null
                            ? "Unable to open registration page."
                            : ex.getMessage()
            );
        }
    }

    @FXML
    private void forgotPassword() {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);

        alert.setTitle("Password assistance");
        alert.setHeaderText("Forgot your password?");
        alert.setContentText(
                "Please contact Dumindu Bookshop support " +
                        "to reset your account password."
        );

        alert.showAndWait();
    }

    private void open(String resource, String title)
            throws Exception {

        var fxmlUrl = getClass().getResource(resource);

        if (fxmlUrl == null) {
            throw new IllegalStateException(
                    "FXML file not found: " + resource
            );
        }

        FXMLLoader loader = new FXMLLoader(fxmlUrl);
        Parent page = loader.load();

        Scene scene = new Scene(page);

        var cssUrl = getClass().getResource("/css/theme.css");

        if (cssUrl != null) {
            scene.getStylesheets().add(
                    cssUrl.toExternalForm()
            );
        }

        Stage stage = (Stage) root.getScene().getWindow();

        stage.setTitle(title);
        stage.setScene(scene);
        stage.setMaximized(true);
    }
}
