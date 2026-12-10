package lk.dumindu.bookshop;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;
import lk.dumindu.bookshop.config.AppConfig;

public class App extends Application {
    @Override
    public void start(Stage stage) throws Exception {
        AppConfig.load();
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/welcome.fxml"));
        Scene scene = new Scene(loader.load(), 1280, 800);
        scene.getStylesheets().add(getClass().getResource("/css/theme.css").toExternalForm());
        stage.setTitle("Dumindu Bookshop");
        stage.setMinWidth(900);
        stage.setMinHeight(620);
        stage.setScene(scene);
        stage.setMaximized(true);
        stage.show();
    }

    public static void main(String[] args) { launch(args); }
}
