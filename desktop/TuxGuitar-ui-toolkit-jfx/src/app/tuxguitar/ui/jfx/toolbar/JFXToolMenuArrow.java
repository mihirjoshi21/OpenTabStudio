package app.tuxguitar.ui.jfx.toolbar;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;

import app.tuxguitar.ui.jfx.resource.JFXImage;
import app.tuxguitar.ui.resource.UIImage;

/** Image of a tool item, with an arrow which shows that there is a menu */
public class JFXToolMenuArrow {

	private static final double WIDTH = 7;
	private static final double HEIGHT = 4;
	private static final double SPACING = 4;

	private JFXToolMenuArrow() {
		super();
	}

	public static Node createGraphic(UIImage image) {
		Region arrow = new Region();
		arrow.setStyle("-fx-shape: 'M 0 0 L 7 0 L 3.5 4 Z'; -fx-background-color: -fx-text-base-color;");
		arrow.setMinSize(WIDTH, HEIGHT);
		arrow.setPrefSize(WIDTH, HEIGHT);
		arrow.setMaxSize(WIDTH, HEIGHT);

		HBox graphic = new HBox(SPACING);
		graphic.setAlignment(Pos.CENTER);
		graphic.setPadding(Insets.EMPTY);
		if( image != null ) {
			graphic.getChildren().add(new ImageView(((JFXImage) image).getHandle()));
		}
		graphic.getChildren().add(arrow);
		return graphic;
	}

	/** @return true if this position is on the arrow, or on its right */
	public static boolean isOnArrow(Button button, double x) {
		return (x >= button.getWidth() - button.getInsets().getRight() - WIDTH - SPACING);
	}
}
