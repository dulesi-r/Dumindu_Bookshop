package lk.dumindu.bookshop.controller;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Stage;
import lk.dumindu.bookshop.service.AuthService;

public class RegisterController {
    @FXML private TextField nameField,emailField,phoneField;
    @FXML private PasswordField passwordField,confirmField;
    @FXML private Label messageLabel;
    private final AuthService auth=new AuthService();

    @FXML private void handleRegister(){
        try{
            if(!passwordField.getText().equals(confirmField.getText())) throw new IllegalArgumentException("Passwords do not match.");
            auth.registerCustomer(nameField.getText(),emailField.getText(),phoneField.getText(),passwordField.getText());
            messageLabel.setText("Account created. Please sign in.");
            backToLogin();
        }catch(Exception e){messageLabel.setText(e.getMessage()==null?"Registration failed.":e.getMessage());}
    }
    @FXML private void backToLogin(){try{
        FXMLLoader l=new FXMLLoader(getClass().getResource("/fxml/login.fxml"));
        Scene s=new Scene(l.load(),1440,900);s.getStylesheets().add(getClass().getResource("/css/theme.css").toExternalForm());
        Stage st=(Stage)nameField.getScene().getWindow();st.setScene(s);st.setTitle("Dumindu Bookshop - Login");
    }catch(Exception e){messageLabel.setText(e.getMessage());}}
}
