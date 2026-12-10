package lk.dumindu.bookshop.controller;

import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;

/** Fixed-design canvas that scales the supplied 1672x941 visual reference to the window. */
final class ReferenceCanvas {
    static final double WIDTH = 1672;
    static final double HEIGHT = 941;
    final Pane overlay = new Pane();

    ReferenceCanvas(StackPane root, String imageResource) {
        Image image = new Image(ReferenceCanvas.class.getResourceAsStream(imageResource));
        ImageView background = new ImageView(image);
        background.setPreserveRatio(false);
        background.fitWidthProperty().bind(root.widthProperty());
        background.fitHeightProperty().bind(root.heightProperty());
        overlay.setPrefSize(WIDTH, HEIGHT);
        overlay.setMinSize(WIDTH, HEIGHT);
        overlay.setMaxSize(WIDTH, HEIGHT);
        overlay.scaleXProperty().bind(root.widthProperty().divide(WIDTH));
        overlay.scaleYProperty().bind(root.heightProperty().divide(HEIGHT));
        root.getChildren().setAll(background, overlay);
    }
}
