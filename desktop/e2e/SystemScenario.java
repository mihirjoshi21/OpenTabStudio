import java.io.File;
import java.net.URL;
import java.nio.file.Files;

import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.printing.PrinterData;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.MenuItem;
import org.eclipse.swt.widgets.Shell;

import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.app.action.impl.file.TGPrintAction;
import app.tuxguitar.app.action.impl.file.TGReadURLAction;
import app.tuxguitar.app.system.icons.TGIconManager;
import app.tuxguitar.app.view.component.tab.TGControl;
import app.tuxguitar.app.view.component.tab.edit.AutoScroll;
import app.tuxguitar.app.view.component.tabfolder.TGTabFolder;
import app.tuxguitar.editor.action.TGActionProcessor;
import app.tuxguitar.graphics.control.print.TGPrintSettings;
import app.tuxguitar.ui.swt.printer.SWTPrinter;
import app.tuxguitar.ui.swt.resource.SWTImage;
import app.tuxguitar.ui.swt.widget.SWTControl;
import app.tuxguitar.util.TGContext;

/** integration in the operating system: mouse, high resolution icons, menu of application, printer, access rights */
public class SystemScenario {

	public static void main(String[] args) throws Exception {
		AppDriver.start(new File(args[0]).toURI().toURL(), new File(args[1]), SystemScenario::run);
	}

	private static TGContext context() {
		return TuxGuitar.getInstance().getContext();
	}

	private static void run(AppDriver app) throws Exception {
		autoScroll(app);
		icons(app);
		applicationMenu(app);
		print(app);
		accessDenied(app);
	}

	private static Control canvas(AppDriver app) {
		return app.ui(() -> ((SWTControl<?>) TGTabFolder.getInstance(context()).findSelectedControl().getCanvas()).getControl());
	}

	private static void mouse(AppDriver app, Control canvas, int type, int button, int x, int y) {
		app.ui(() -> {
			Event event = new Event();
			event.button = button;
			event.x = x;
			event.y = y;
			canvas.notifyListeners(type, event);
			return null;
		});
	}

	private static void autoScroll(AppDriver app) {
		Control canvas = canvas(app);
		TGControl control = app.ui(() -> TGTabFolder.getInstance(context()).findSelectedControl());
		AutoScroll scroll = app.ui(() -> app.tablature().getEditorKit().getMouseKit().getAutoScroll());
		int start = app.ui(control::getScrollY);
		// click, then move
		mouse(app, canvas, SWT.MouseDown, 2, 200, 100);
		mouse(app, canvas, SWT.MouseUp, 2, 200, 100);
		app.check("middle click starts scrolling mode", scroll.isActive());
		app.pause(200);
		app.check("no scroll while pointer is not moved", app.ui(control::getScrollY) == start);
		mouse(app, canvas, SWT.MouseMove, 0, 200, 200);
		app.check("view scrolls down", app.eventually(() -> app.ui(control::getScrollY) > start + 30));
		mouse(app, canvas, SWT.MouseMove, 0, 200, 0);
		app.check("view scrolls up", app.eventually(() -> app.ui(control::getScrollY) == 0));
		mouse(app, canvas, SWT.MouseDown, 2, 200, 0);
		mouse(app, canvas, SWT.MouseUp, 2, 200, 0);
		app.check("second click stops scrolling mode", !scroll.isActive());
		// hold and move
		mouse(app, canvas, SWT.MouseDown, 2, 200, 100);
		mouse(app, canvas, SWT.MouseMove, 0, 200, 220);
		app.check("view scrolls while button is held", app.eventually(() -> app.ui(control::getScrollY) > 30));
		mouse(app, canvas, SWT.MouseUp, 2, 200, 220);
		app.check("scrolling stops when button is released", !scroll.isActive());
		int stopped = app.ui(control::getScrollY);
		app.pause(200);
		app.check("position is kept", app.ui(control::getScrollY) == stopped);
		app.check("speed", AutoScroll.getSpeed(5) == 0 && AutoScroll.getSpeed(-5) == 0 && AutoScroll.getSpeed(100) > AutoScroll.getSpeed(30) && AutoScroll.getSpeed(-100) == -AutoScroll.getSpeed(100));
	}

	private static void icons(AppDriver app) {
		Image image = app.ui(() -> ((SWTImage) TGIconManager.getInstance(context()).getImageByName(TGIconManager.EFFECT_BEND)).getHandle());
		app.check("size of icon is not modified", app.ui(() -> image.getBounds().width) == 22);
		app.check("icon has 2 times more pixels on a high resolution screen", app.ui(() -> image.getImageData(200).width) == 44);
	}

	private static void applicationMenu(AppDriver app) {
		Menu menu = app.ui(() -> Display.getDefault().getSystemMenu());
		if (menu == null) {
			System.out.println("no application menu on this system");
			return;
		}
		MenuItem settings = app.ui(() -> {
			for (MenuItem item : menu.getItems()) {
				if (item.getID() == SWT.ID_PREFERENCES) {
					return item;
				}
			}
			return null;
		});
		app.check("application menu has settings", settings != null && app.ui(settings::isEnabled));
		app.check("title of settings: " + app.ui(settings::getText), app.ui(settings::getText).startsWith("Settings"));
	}

	private static void print(AppDriver app) throws Exception {
		File pdf = new File(System.getProperty("java.io.tmpdir"), "printed.pdf");
		pdf.delete();
		PrinterData[] printers = app.ui(org.eclipse.swt.printing.Printer::getPrinterList);
		System.out.println("printers: " + printers.length);
		PrinterData data = (printers.length > 0 ? printers[0] : new PrinterData("Mac", ""));
		data.printToFile = true;
		data.fileName = pdf.getAbsolutePath();
		TGPrintSettings settings = new TGPrintSettings();
		settings.setFromMeasure(1);
		settings.setToMeasure(app.song().countMeasureHeaders());
		settings.setTrackNumber(1);
		SWTPrinter printer = app.ui(() -> new SWTPrinter(data));
		TGActionProcessor processor = new TGActionProcessor(context(), TGPrintAction.NAME);
		processor.setAttribute(TGPrintSettings.ATTRIBUTE_PRINT_STYLES, settings);
		processor.setAttribute(TGPrintAction.ATTRIBUTE_PRINTER, printer);
		new Thread(processor::process).start();
		boolean printed = app.eventually(() -> pdf.length() > 1000 || !app.dialogs().isEmpty());
		app.check("document is printed to a PDF file", printed && pdf.length() > 1000);
		if (pdf.exists()) {
			app.check("PDF is valid", new String(Files.readAllBytes(pdf.toPath()), "ISO-8859-1").startsWith("%PDF"));
		}
		for (Shell dialog : app.dialogs()) {
			app.capture(dialog, "print-error");
			app.ui(() -> { dialog.close(); return null; });
		}
	}

	private static void accessDenied(AppDriver app) throws Exception {
		File file = File.createTempFile("protected", ".tg");
		file.setReadable(false);
		app.check("unreadable file is detected", TGReadURLAction.getUnreadableFile(file.toURI().toURL()) != null);
		app.check("missing file is not an access problem", TGReadURLAction.getUnreadableFile(new URL("file:/does/not/exist.tg")) == null);
		file.delete();
	}
}
