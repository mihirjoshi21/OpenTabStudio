import org.eclipse.swt.internal.cocoa.NSBitmapImageRep;
import org.eclipse.swt.internal.cocoa.NSData;
import org.eclipse.swt.internal.cocoa.NSRect;
import org.eclipse.swt.internal.cocoa.NSView;
import org.eclipse.swt.internal.cocoa.OS;
import org.eclipse.swt.widgets.Shell;

import java.nio.file.Files;
import java.nio.file.Paths;

/** the window draws itself in a file: no need for a permission to record the screen */
public class CocoaCapture {

	public static void capture(Shell shell, String file) throws Exception {
		NSView view = shell.view.window().contentView();
		NSRect bounds = view.bounds();
		NSBitmapImageRep image = view.bitmapImageRepForCachingDisplayInRect(bounds);
		view.cacheDisplayInRect(bounds, image);
		NSData tiff = new NSData(OS.objc_msgSend(image.id, OS.sel_TIFFRepresentation));
		byte[] bytes = new byte[(int) tiff.length()];
		org.eclipse.swt.internal.C.memmove(bytes, tiff.bytes(), bytes.length);
		Files.write(Paths.get(file), bytes);
	}
}
