// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.ui.jfx.event;

import javafx.event.EventHandler;
import javafx.scene.input.KeyEvent;

import app.tuxguitar.ui.event.UIKeyEvent;
import app.tuxguitar.ui.event.UIKeyPressedListenerManager;
import app.tuxguitar.ui.jfx.resource.JFXKey;
import app.tuxguitar.ui.resource.UIKeyCombination;
import app.tuxguitar.ui.jfx.widget.JFXEventReceiver;

public class JFXKeyPressedListenerManager extends UIKeyPressedListenerManager implements EventHandler<KeyEvent> {

	private JFXEventReceiver<?> control;

	public JFXKeyPressedListenerManager(JFXEventReceiver<?> control) {
		this.control = control;
	}

	public void handle(KeyEvent event) {
		if(!this.control.isIgnoreEvents()) {
			UIKeyCombination keyCombination = JFXKey.getCombination(event);
			if( JFXShortcutFilter.getInstance().accept(keyCombination, JFXShortcutFilter.Source.CONTROL, System.currentTimeMillis()) ) {
				this.onKeyPressed(new UIKeyEvent(this.control, keyCombination));
			}

			event.consume();
		}
	}
}
