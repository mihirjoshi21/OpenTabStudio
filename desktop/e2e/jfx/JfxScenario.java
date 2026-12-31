import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.function.BooleanSupplier;

import javax.imageio.ImageIO;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import javafx.stage.Window;

import com.sun.glass.ui.Application;

import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.app.document.TGDocumentListManager;
import app.tuxguitar.app.view.component.tab.Caret;
import app.tuxguitar.song.models.TGDivisionType;
import app.tuxguitar.ui.jfx.event.JFXShortcutFilter;

/** JavaFX version of the application: usage JfxScenario [file to open] [output directory] */
public class JfxScenario {

	private static int checks;
	private static int failures;

	public static void main(String[] args) throws Exception {
		Thread thread = new Thread(() -> {
			try {
				eventually(() -> TuxGuitar.getInstance().isInitialized());
				Thread.sleep(2500);
				run(new File(args[0]), new File(args[1]));
			} catch (Throwable e) {
				failures++;
				e.printStackTrace(System.out);
			}
			System.out.println(checks + " checks, " + failures + " failures");
			Runtime.getRuntime().halt(failures == 0 ? 0 : 1);
		});
		thread.setDaemon(true);
		thread.start();
		TuxGuitar.getInstance().createApplication(null);
	}

	private static void check(String label, boolean condition) {
		checks++;
		failures += (condition ? 0 : 1);
		System.out.println((condition ? "ok   " : "FAIL ") + label);
	}

	private static boolean eventually(BooleanSupplier condition) {
		long end = System.currentTimeMillis() + 15000;
		while (System.currentTimeMillis() < end) {
			try {
				if (condition.getAsBoolean()) return true;
				Thread.sleep(50);
			} catch (Exception e) {
				// not ready
			}
		}
		return false;
	}

	private static <T> T ui(Callable<T> callable) throws Exception {
		FutureTask<T> task = new FutureTask<T>(callable);
		Platform.runLater(task);
		return task.get();
	}

	private static Caret caret() {
		return TuxGuitar.getInstance().getTablatureEditor().getTablature().getCaret();
	}

	private static MenuItem find(List<? extends MenuItem> items, String... path) {
		for (MenuItem item : items) {
			if (item.getText() != null && item.getText().replace("_", "").replace("&", "").equals(path[0])) {
				if (path.length == 1) return item;
				return find(((Menu) item).getItems(), java.util.Arrays.copyOfRange(path, 1, path.length));
			}
		}
		throw new IllegalArgumentException("no menu " + path[0]);
	}

	private static String text(String key) {
		return TuxGuitar.getProperty(key);
	}

	private static void capture(Scene scene, File file) throws Exception {
		WritableImage image = ui(() -> scene.getRoot().snapshot(null, new WritableImage((int) scene.getWidth(), (int) scene.getHeight())));
		BufferedImage result = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_ARGB);
		for (int x = 0; x < result.getWidth(); x++) {
			for (int y = 0; y < result.getHeight(); y++) {
				result.setRGB(x, y, image.getPixelReader().getArgb(x, y));
			}
		}
		ImageIO.write(result, "png", file);
	}

	private static MouseEvent press(Button button, double x) {
		javafx.geometry.Point2D point = button.localToScene(x, button.getHeight() / 2);
		return new MouseEvent(MouseEvent.MOUSE_PRESSED, point.getX(), point.getY(), 0, 0, MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, true, false, false, null);
	}

	private static void run(File file, File output) throws Exception {
		output.mkdirs();
		Stage stage = ui(() -> (Stage) Window.getWindows().get(0));
		Scene scene = stage.getScene();
		MenuBar menuBar = ui(() -> (MenuBar) scene.getRoot().lookup(".menu-bar"));

		for (Window window : ui(() -> new java.util.ArrayList<Window>(Window.getWindows()))) {
			System.out.println(window.getClass().getSimpleName() + " " + window.getWidth() + "x" + window.getHeight() + " scene " + window.getScene().getWidth() + "x" + window.getScene().getHeight() + " root " + window.getScene().getRoot().getLayoutBounds());
		}
		// same key received by control and by menu
		JFXShortcutFilter filter = JFXShortcutFilter.getInstance();
		MenuItem next = ui(() -> find(menuBar.getMenus(), text("beat"), text("duration")));
		check("menu duration", next != null);
		app.tuxguitar.ui.resource.UIKeyCombination up = new app.tuxguitar.ui.resource.UIKeyCombination(java.util.Arrays.asList(app.tuxguitar.ui.resource.UIKey.SHIFT, app.tuxguitar.ui.resource.UIKey.UP));
		check("first event is processed", filter.accept(up, JFXShortcutFilter.Source.MENU, 1000));
		check("same key from the control is ignored", !filter.accept(up, JFXShortcutFilter.Source.CONTROL, 1010));
		check("repeated key is processed", filter.accept(up, JFXShortcutFilter.Source.CONTROL, 1030) && !filter.accept(up, JFXShortcutFilter.Source.MENU, 1035) && filter.accept(up, JFXShortcutFilter.Source.MENU, 1060));
		check("later key is processed", filter.accept(up, JFXShortcutFilter.Source.CONTROL, 2000));

		// other divisions
		MenuItem division = ui(() -> find(menuBar.getMenus(), text("beat"), text("duration"), text("duration.division-type")));
		check("menu with all divisions: " + (division instanceof Menu ? ((Menu) division).getItems().size() : 0), division instanceof Menu && ((Menu) division).getItems().size() >= TGDivisionType.DIVISION_TYPES.length);
		ui(() -> { ((Menu) division).getItems().get(3).fire(); return null; });
		check("other division is selected", eventually(() -> caret().getDuration().getDivision().getEnters() != 1 && caret().getDuration().getDivision().getEnters() != 3));
		Button button = null;
		for (Node node : ui(() -> scene.getRoot().lookupAll(".button"))) {
			if (node instanceof Button && ((Button) node).getTooltip() != null && text("duration.division-type").equals(((Button) node).getTooltip().getText())) {
				button = (Button) node;
			}
		}
		check("division button", button != null);
		Button found = button;
		int windows = ui(() -> Window.getWindows().size());
		ui(() -> {
			found.fireEvent(press(found, found.getWidth() - 6));
			found.fireEvent(new ActionEvent());
			return null;
		});
		check("arrow of division button opens the list", eventually(() -> {
			try {
				return ui(() -> Window.getWindows().size()) > windows;
			} catch (Exception e) {
				return false;
			}
		}));
		capture(scene, new File(output, "window.png"));

		// file opened by the system
		Method notify = Application.class.getDeclaredMethod("notifyOpenFiles", String[].class);
		notify.setAccessible(true);
		ui(() -> notify.invoke(Application.GetApplication(), (Object) new String[] {file.getAbsolutePath()}));
		check("file is opened when the system asks for it", eventually(() -> file.toURI().equals(TGDocumentListManager.getInstance(TuxGuitar.getInstance().getContext()).findCurrentDocument().getUri())));

		// menu of application
		try {
			Method method = Application.GetApplication().getClass().getMethod("getAppleMenu");
			method.setAccessible(true);
			Object menu = method.invoke(Application.GetApplication());
			String title = ui(() -> ((com.sun.glass.ui.MenuItem) ((com.sun.glass.ui.Menu) menu).getItems().get(0)).getTitle());
			check("settings in the menu of the application: " + title, title.equals(text("tools.settings")));
			ui(() -> { ((com.sun.glass.ui.MenuItem) ((com.sun.glass.ui.Menu) menu).getItems().get(0)).getCallback().action(); return null; });
			check("settings are opened", eventually(() -> {
				try {
					return ui(() -> Window.getWindows().stream().filter(w -> w instanceof Stage).count()) > 1;
				} catch (Exception e) {
					return false;
				}
			}));
		} catch (NoSuchMethodException e) {
			System.out.println("no application menu on this system");
		}
	}
}
