package app.tuxguitar.ui.jfx.event;

import app.tuxguitar.ui.resource.UIKeyCombination;

/**
 * With the system menu bar of macOS, the same key can be received 2 times: by the focused control, and by the menu item with this shortcut.
 * In this case the second one is ignored.
 */
public class JFXShortcutFilter {

	public enum Source { CONTROL, MENU }

	private static final long MAX_DELAY = 200;

	private static final JFXShortcutFilter instance = new JFXShortcutFilter();

	private UIKeyCombination keyCombination;
	private Source source;
	private long time;

	public static JFXShortcutFilter getInstance() {
		return instance;
	}

	/** @return false if this key was already processed by the other source */
	public synchronized boolean accept(UIKeyCombination keyCombination, Source source, long time) {
		if (keyCombination == null) {
			return true;
		}
		if (this.source != null && this.source != source && time - this.time <= MAX_DELAY && keyCombination.equals(this.keyCombination)) {
			this.source = null;
			return false;
		}
		this.keyCombination = keyCombination;
		this.source = source;
		this.time = time;
		return true;
	}
}
