import java.io.File;

import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.Text;

import app.tuxguitar.app.TuxGuitar;

/** tools which help to edit a song */
public class EditingScenario {

	public static void main(String[] args) throws Exception {
		AppDriver.start(new File(args[0]).toURI().toURL(), new File(args[1]), app -> run(app));
	}

	private static String text(String key) {
		return TuxGuitar.getProperty(key);
	}

	private static Shell openPalette(AppDriver app, String typed) {
		app.click(text("tools"), text("command-palette"));
		Shell palette = app.waitForDialog(text("command-palette"));
		app.ui(() -> {
			AppDriver.controls(palette, Text.class).get(0).setText(typed);
			return null;
		});
		app.pause(200);
		return palette;
	}

	private static String selected(AppDriver app, Shell palette) {
		return app.ui(() -> {
			Table table = AppDriver.controls(palette, Table.class).get(0);
			return table.getSelectionCount() == 0 ? "" : table.getSelection()[0].getText(0);
		});
	}

	private static void commandPalette(AppDriver app) throws Exception {
		int tracks = app.song().countTracks();
		String name = text("action.track.add-new");
		Shell palette = openPalette(app, name.toUpperCase());
		app.check("palette: command is found", selected(app, palette).equals(name));
		app.capture(palette, "01-palette");
		app.clickButton(palette, text("command-palette.execute"));
		app.check("palette: command is executed", app.eventually(() -> app.song().countTracks() == tracks + 1));
		app.check("palette: closed", app.ui(() -> palette.isDisposed()));
		app.click(text("edit"), text("edit.undo"));
		app.check("palette: command can be undone", app.eventually(() -> app.song().countTracks() == tracks));

		Shell second = openPalette(app, "");
		app.check("palette: last command comes first", selected(app, second).equals(name));
		app.ui(() -> {
			Event event = new Event();
			event.keyCode = SWT.ARROW_DOWN;
			AppDriver.controls(second, Text.class).get(0).notifyListeners(SWT.KeyDown, event);
			return null;
		});
		app.check("palette: next command with keyboard", !selected(app, second).isEmpty() && !selected(app, second).equals(name));
		app.ui(() -> {
			AppDriver.controls(second, Text.class).get(0).setText("nothing has this name");
			return null;
		});
		app.check("palette: nothing found", selected(app, second).isEmpty());
		app.clickButton(second, text("command-palette.execute"));
		app.check("palette: nothing to execute", !app.ui(() -> second.isDisposed()));
		app.clickButton(second, text("cancel"));
		app.check("palette: cancelled", app.eventually(() -> second.isDisposed()));
	}

	public static void run(AppDriver app) throws Exception {
		commandPalette(app);
	}
}
