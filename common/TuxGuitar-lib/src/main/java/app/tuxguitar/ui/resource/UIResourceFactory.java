// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.ui.resource;

import java.io.InputStream;

public interface UIResourceFactory {

	UIColor createColor(int red, int green, int blue);

	UIColor createColor(UIColorModel model);

	UIFont createFont(String name, float height, boolean bold, boolean italic);

	UIFont createFont(UIFontModel model);

	UIImage createImage(float width, float height);

	UIImage createImage(InputStream inputStream);

	/** @param highResolution same picture with 2 times more pixels, for screens which can display it. Size is not modified */
	default UIImage createImage(InputStream inputStream, InputStream highResolution) {
		return this.createImage(inputStream);
	}
}
