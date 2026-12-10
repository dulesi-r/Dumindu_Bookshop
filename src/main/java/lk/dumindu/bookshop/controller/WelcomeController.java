package lk.dumindu.bookshop.controller;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

public class WelcomeController {
    @FXML private StackPane root;
    @FXML private TextField searchField;

    @FXML
    private void goHome() {
        // Already on the welcome page.
    }

    @FXML
    private void openLogin() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/login.fxml"));
            Scene scene = new Scene(loader.load());
            scene.getStylesheets().add(getClass().getResource("/css/theme.css").toExternalForm());
            Stage stage = (Stage) root.getScene().getWindow();
            stage.setTitle("Dumindu Bookshop - Login");
            stage.setScene(scene);
            stage.setMaximized(true);
        } catch (Exception ex) {
            showInfo("Unable to open login", ex.getMessage());
        }
    }

    @FXML
    private void aboutUs() {
        showInfo("About Dumindu Bookshop",
                "Your knowledge partner for books, stationery, office supplies and art & crafts.");
    }

    @FXML
    private void contactUs() {
        showInfo("Contact Dumindu Bookshop",
                "Please contact the shop for product, delivery and order enquiries.");
    }

    private void showInfo(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}
