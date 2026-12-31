// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.ui.jfx.toolbar;

import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Bounds;
import javafx.scene.input.MouseEvent;

import app.tuxguitar.ui.event.UISelectionListener;
import app.tuxguitar.ui.jfx.event.JFXSelectionListenerManager;
import app.tuxguitar.ui.jfx.menu.JFXPopupMenu;
import app.tuxguitar.ui.jfx.widget.JFXButton;
import app.tuxguitar.ui.menu.UIMenu;
import app.tuxguitar.ui.menu.UIPopupMenu;
import app.tuxguitar.ui.resource.UIImage;
import app.tuxguitar.ui.resource.UIPosition;
import app.tuxguitar.ui.toolbar.UIToolActionMenuItem;

public class JFXToolActionMenuItem extends JFXButton implements UIToolActionMenuItem {

	private Double mouseX;
	private JFXToolBar toolBar;
	private UIPopupMenu menu;
	private JFXSelectionListenerManager<ActionEvent> selectionListener;

	public JFXToolActionMenuItem(JFXToolBar parent) {
		super(parent);

		this.toolBar = parent;
		this.menu = new JFXPopupMenu(parent.getControl().getScene().getWindow());
		this.selectionListener = new JFXSelectionListenerManager<ActionEvent>(this);

		this.getControl().setFocusTraversable(false);
		this.getControl().setOnMousePressed(new EventHandler<MouseEvent>() {
			public void handle(MouseEvent event) {
				JFXToolActionMenuItem.this.handleMouseEvent(event);
			}
		});
		this.getControl().setOnAction(new EventHandler<ActionEvent>() {
			public void handle(ActionEvent event) {
				JFXToolActionMenuItem.this.handleActionEvent(event);
			}
		});
	}

	public void addSelectionListener(UISelectionListener listener) {
		this.selectionListener.addListener(listener);
	}

	public void removeSelectionListener(UISelectionListener listener) {
		this.selectionListener.removeListener(listener);
	}

	@Override
	public void setImage(UIImage image) {
		boolean firstImage = (this.getImage() == null && image != null);
		super.setImage(image);

		this.getControl().setGraphic(JFXToolMenuArrow.createGraphic(image));
		if( firstImage && this.toolBar.getBounds().getWidth() > 0 ) {
			// width of the item is modified
			this.toolBar.layout();
		}
	}

	public UIMenu getMenu() {
		return this.menu;
	}

	public void openMenu() {
        Bounds bounds = this.getControl().getBoundsInLocal();
        Bounds screenBounds = this.getControl().localToScreen(bounds);

		this.menu.open(new UIPosition((float) screenBounds.getMinX(), (float) (screenBounds.getMinY() + bounds.getHeight())));
	}

	public void handleActionEvent(ActionEvent event) {
		if( this.mouseX == null || !JFXToolMenuArrow.isOnArrow(this.getControl(), this.mouseX) ) {
			this.selectionListener.handle(event);
		} else {
			this.openMenu();
		}
	}

	public void handleMouseEvent(MouseEvent event) {
		this.mouseX = event.getX();
	}
}
