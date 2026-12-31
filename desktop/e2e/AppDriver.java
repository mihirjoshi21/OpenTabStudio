import java.io.File;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.BooleanSupplier;

import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.ImageLoader;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.MenuItem;
import org.eclipse.swt.widgets.Shell;

import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.app.view.component.tab.Caret;
import app.tuxguitar.app.view.component.tab.Tablature;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGSong;

/**
 * Drives the real application: it is started normally, then menus and dialogs are operated from another thread.
 */
public class AppDriver {

	public interface Scenario {
		void run(AppDriver app) throws Exception;
	}

	private static final long TIMEOUT = 15000;

	private final File output;
	private final List<String> failures = new ArrayList<String>();
	private int checks;

	private AppDriver(File output) {
		this.output = output;
	}

	/** has to be called from main thread. Never returns */
	public static void start(URL url, File output, Scenario scenario) {
		output.mkdirs();
		AppDriver driver = new AppDriver(output);
		Thread thread = new Thread(() -> {
			int status = 1;
			try {
				driver.waitFor("application started", () -> TuxGuitar.getInstance().isInitialized() && driver.song() != null);
				driver.pause(1500);
				scenario.run(driver);
				status = (driver.failures.isEmpty() ? 0 : 1);
			} catch (Throwable t) {
				StringWriter trace = new StringWriter();
				t.printStackTrace(new PrintWriter(trace));
				System.out.println("FAIL " + trace);
			}
			System.out.println(driver.checks + " checks, " + driver.failures.size() + " failures");
			System.out.flush();
			Runtime.getRuntime().halt(status);
		});
		thread.setDaemon(true);
		thread.start();
		TuxGuitar.getInstance().createApplication(url);
	}

	public void check(String label, boolean condition) {
		this.checks++;
		if (!condition) {
			this.failures.add(label);
		}
		System.out.println((condition ? "ok   " : "FAIL ") + label);
	}

	public void pause(long delay) {
		try {
			Thread.sleep(delay);
		} catch (InterruptedException e) {
			throw new RuntimeException(e);
		}
	}

	/** actions are asynchronous */
	public boolean eventually(BooleanSupplier condition) {
		long end = System.currentTimeMillis() + TIMEOUT;
		while (System.currentTimeMillis() < end) {
			if (condition.getAsBoolean()) {
				return true;
			}
			this.pause(20);
		}
		return false;
	}

	public void waitFor(String label, BooleanSupplier condition) {
		if (!this.eventually(condition)) {
			throw new RuntimeException("timeout: " + label);
		}
	}

	public <T> T ui(Callable<T> callable) {
		Object[] result = new Object[2];
		Display.getDefault().syncExec(() -> {
			try {
				result[0] = callable.call();
			} catch (Throwable t) {
				result[1] = t;
			}
		});
		if (result[1] != null) {
			throw new RuntimeException((Throwable) result[1]);
		}
		@SuppressWarnings("unchecked")
		T value = (T) result[0];
		return value;
	}

	public Tablature tablature() {
		return TuxGuitar.getInstance().getTablatureEditor().getTablature();
	}

	public Caret caret() {
		return this.tablature().getCaret();
	}

	public TGSong song() {
		return TuxGuitar.getInstance().getDocumentManager().getSong();
	}

	/** numbers start at 1 */
	public TGMeasure measure(int track, int measure) {
		return this.song().getTrack(track - 1).getMeasure(measure - 1);
	}

	public TGBeat beat(int track, int measure, int beat) {
		return this.measure(track, measure).getBeat(beat - 1);
	}

	public void select(TGBeat first, TGBeat last) {
		this.ui(() -> {
			this.tablature().getSelector().clearSelection();
			int string = (first.isRestBeat() ? 1 : first.getVoice(0).getNote(0).getString());
			this.caret().update(first.getMeasure().getTrack().getNumber(), first.getStart(), string);
			if (first != last) {
				this.tablature().getSelector().initializeSelection(first);
				this.tablature().getSelector().updateSelection(last);
			}
			TuxGuitar.getInstance().updateCache(true);
			return null;
		});
		this.pause(100);
	}

	public Shell shell() {
		return this.ui(() -> {
			for (Shell shell : Display.getDefault().getShells()) {
				if (shell.getMenuBar() != null) return shell;
			}
			return null;
		});
	}

	/** open windows, except main one */
	public List<Shell> dialogs() {
		Shell main = this.shell();
		return this.ui(() -> {
			List<Shell> dialogs = new ArrayList<Shell>();
			for (Shell shell : Display.getDefault().getShells()) {
				if (shell != main && shell.isVisible()) dialogs.add(shell);
			}
			return dialogs;
		});
	}

	public Shell waitForDialog(String title) {
		this.waitFor("dialog " + title, () -> this.findDialog(title) != null);
		this.pause(300);
		return this.findDialog(title);
	}

	private Shell findDialog(String title) {
		for (Shell shell : this.dialogs()) {
			if (this.ui(() -> shell.isDisposed() ? "" : shell.getText()).equals(title)) return shell;
		}
		return null;
	}

	/** labels, from menu bar to item */
	public MenuItem menu(String... path) {
		Shell shell = this.shell();
		return this.ui(() -> {
			Menu menu = shell.getMenuBar();
			MenuItem found = null;
			for (String label : path) {
				found = null;
				for (MenuItem item : menu.getItems()) {
					if (clean(item.getText()).equals(label)) found = item;
				}
				if (found == null) {
					StringBuilder labels = new StringBuilder();
					for (MenuItem item : menu.getItems()) labels.append("[" + clean(item.getText()) + "]");
					throw new IllegalArgumentException("no menu " + label + " in " + labels);
				}
				menu = found.getMenu();
				if (menu != null) {
					menu.notifyListeners(SWT.Show, new Event());
				}
			}
			return found;
		});
	}

	private static String clean(String text) {
		int accelerator = text.indexOf('\t');
		return (accelerator >= 0 ? text.substring(0, accelerator) : text).replace("&", "");
	}

	public void click(String... path) {
		MenuItem item = this.menu(path);
		this.ui(() -> {
			if (!item.isEnabled()) {
				throw new IllegalStateException("disabled: " + String.join(" > ", path));
			}
			if ((item.getStyle() & SWT.CHECK) != 0) {
				item.setSelection(!item.getSelection());
			}
			if ((item.getStyle() & SWT.RADIO) != 0) {
				for (MenuItem other : item.getParent().getItems()) {
					if ((other.getStyle() & SWT.RADIO) != 0) other.setSelection(other == item);
				}
			}
			item.notifyListeners(SWT.Selection, new Event());
			return null;
		});
		this.pause(150);
	}

	public boolean isChecked(String... path) {
		MenuItem item = this.menu(path);
		return this.ui(() -> item.getSelection());
	}

	public boolean isEnabled(String... path) {
		MenuItem item = this.menu(path);
		return this.ui(() -> item.isEnabled());
	}

	public void clickButton(Shell shell, String label) {
		this.ui(() -> {
			for (Button button : controls(shell, Button.class)) {
				if (clean(button.getText()).equals(label)) {
					button.notifyListeners(SWT.Selection, new Event());
					return null;
				}
			}
			throw new IllegalArgumentException("no button " + label);
		});
		this.pause(300);
	}

	public static <T extends Control> List<T> controls(Composite parent, Class<T> type) {
		List<T> found = new ArrayList<T>();
		for (Control child : parent.getChildren()) {
			if (type.isInstance(child)) found.add(type.cast(child));
			if (child instanceof Composite) found.addAll(controls((Composite) child, type));
		}
		return found;
	}

	public ImageData capture(String name) {
		return this.capture(this.shell(), name);
	}

	/** picture of a window of this application: nothing else on the screen is captured */
	public ImageData capture(Shell shell, String name) {
		this.pause(400);
		String file = new File(this.output, name + ".png").getAbsolutePath();
		if (SWT.getPlatform().equals("cocoa")) {
			// Control.print is not supported for a window
			this.ui(() -> {
				Class.forName("CocoaCapture").getMethod("capture", Shell.class, String.class).invoke(null, shell, file + ".tiff");
				return null;
			});
			try {
				new ProcessBuilder("sips", "-s", "format", "png", file + ".tiff", "--out", file).redirectOutput(ProcessBuilder.Redirect.DISCARD).start().waitFor();
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
			new File(file + ".tiff").delete();
		} else {
			this.ui(() -> {
				Rectangle area = shell.getClientArea();
				Image image = new Image(shell.getDisplay(), area.width, area.height);
				GC gc = new GC(image);
				shell.print(gc);
				gc.dispose();
				ImageLoader loader = new ImageLoader();
				loader.data = new ImageData[] {image.getImageData()};
				loader.save(file, SWT.IMAGE_PNG);
				image.dispose();
				return null;
			});
		}
		ImageData data = (new File(file).exists() ? new ImageData(file) : null);
		this.check("picture " + name + " is not blank", data != null && !isBlank(data));
		return data;
	}

	private static boolean isBlank(ImageData data) {
		int first = data.getPixel(data.width / 2, data.height / 2);
		for (int x = 0; x < data.width; x += 3) {
			for (int y = 0; y < data.height; y += 3) {
				if (data.getPixel(x, y) != first) return false;
			}
		}
		return true;
	}
}
