// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.ui;

import java.net.URL;

import app.tuxguitar.ui.appearance.UIAppearance;

public interface UIApplication extends UIComponent {

	UIFactory getFactory();

	UIAppearance getAppearance();

	void openUrl(URL url);

	void start(Runnable runnable);

	void runInUiThread(Runnable runnable);

	boolean isInUiThread();

	/** to be called from UI thread. If files were already requested, listener is called immediately */
	default void setOpenFilesListener(UIOpenFilesListener listener) {
		// not supported by default
	}

	/** adds an item in the menu of the application, if the operating system has one (macOS) */
	default void addApplicationMenuItem(String text, Runnable action) {
		// not supported by default
	}
}
