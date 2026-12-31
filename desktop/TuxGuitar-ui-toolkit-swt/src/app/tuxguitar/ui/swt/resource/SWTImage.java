// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.ui.swt.resource;

import java.io.InputStream;

import org.eclipse.swt.graphics.Device;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.ImageDataProvider;
import app.tuxguitar.ui.resource.UIImage;
import app.tuxguitar.ui.resource.UIPainter;
import app.tuxguitar.ui.swt.SWTComponent;

public class SWTImage extends SWTComponent<Image> implements UIImage {

	public SWTImage( Image handle ){
		super(handle);
	}

	public SWTImage(Device device, float width, float height ){
		this(new Image(device, Math.round(width), Math.round(height)));
	}

	public SWTImage(Device device, InputStream inputStream){
		this(new Image(device, new ImageData(inputStream)));
	}

	public SWTImage(Device device, InputStream inputStream, InputStream highResolution) {
		this(createImage(device, new ImageData(inputStream), new ImageData(highResolution)));
	}

	private static Image createImage(Device device, ImageData normal, ImageData high) {
		if (high.width != 2 * normal.width || high.height != 2 * normal.height) {
			return new Image(device, normal);
		}
		// null: SWT computes the other sizes
		return new Image(device, (ImageDataProvider) zoom -> (zoom == 100 ? normal : zoom == 200 ? high : null));
	}

	public UIPainter createPainter() {
		return new SWTPainter(this.getControl());
	}

	public float getWidth() {
		return this.getControl().getBounds().width;
	}

	public float getHeight() {
		return this.getControl().getBounds().height;
	}

	public Image getHandle(){
		return this.getControl();
	}

	public boolean isDisposed(){
		return this.getControl().isDisposed();
	}

	public void dispose(){
		this.getControl().dispose();
	}
}
